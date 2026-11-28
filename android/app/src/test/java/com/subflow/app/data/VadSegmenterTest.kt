package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class VadSegmenterTest {

    @Test
    fun silenceProducesNoChunks() {
        val chunks = detect(silence(3_000))
        assertTrue(chunks.isEmpty())
    }

    @Test
    fun emptyAudioProducesNoChunks() {
        val wav = writeWav(FloatArray(0))
        wav.useFile { file ->
            WavReader(file).use { reader ->
                assertTrue(VadSegmenter.detect(reader).isEmpty())
            }
        }
    }

    @Test
    fun singleBurstBecomesOneChunk() {
        val chunks = detect(silence(1_000) + tone(1_000) + silence(1_000))
        assertEquals(1, chunks.size)
    }

    @Test
    fun twoBurstsWithLongPauseStaySeparate() {
        val chunks = detect(tone(800) + silence(1_000) + tone(800))
        assertEquals(2, chunks.size)
        assertTrue(chunks[0].endSample < chunks[1].startSample)
    }

    @Test
    fun shortBlipIsPaddedIntoAChunk() {
        // Pre/post roll add 500 ms, so even a 100 ms blip clears the 350 ms
        // minimum. This documents the shipped behaviour instead of guessing
        // at it; D5 may tighten it when subtitles are evaluated.
        val chunks = detect(silence(500) + tone(100) + silence(500))
        assertEquals(1, chunks.size)
        assertTrue(chunks[0].endSample - chunks[0].startSample >= 500)
    }

    @Test
    fun shortBlipMatchesTheShippedVadToo() {
        val samples = silence(500) + tone(100) + silence(500)
        assertEquals(
            legacyDetect(samples),
            detect(samples).map { it.startSample to it.endSample },
        )
    }

    @Test
    fun speechBoundsStartAfterThePaddedStart() {
        // Subtitle timing uses speechStartSample; the padding is only for the
        // recognizer. This is the fix for "subtitle appears before the voice".
        val chunks = detect(silence(2_000) + tone(1_000) + silence(2_000))
        assertEquals(1, chunks.size)
        val chunk = chunks[0]
        assertTrue(chunk.startSample < chunk.speechStartSample)
        val leadMs = (chunk.speechStartSample - chunk.startSample) * 1000 / 16_000
        assertTrue("pre-roll lead was " + leadMs, leadMs in 150..250)
        assertTrue(chunk.speechEndSample <= chunk.endSample)
    }

    @Test
    fun longContinuousSpeechIsSplitIntoWindows() {
        // 20 s of unbroken speech used to become one 25 s window; several
        // speakers in one window wreck both ASR and translation.
        val chunks = detect(tone(20_000))
        assertTrue("expected a split, got " + chunks.size, chunks.size >= 2)
        assertTrue(chunks.all { it.speechEndSample - it.speechStartSample <= 10_600L * 16 })
        // Split parts must not overlap and must stay ordered.
        for (i in 1 until chunks.size) {
            assertTrue(chunks[i].speechStartSample >= chunks[i - 1].speechEndSample)
        }
    }

    @Test
    fun splitPrefersAQuietMoment() {
        // Loud speech with a 300 ms softer stretch at 6 s: too short to close
        // the run, but exactly where a sentence break belongs.
        val samples = tone(6_000) + tone(300, amplitude = 0.02f) + tone(6_000)
        val chunks = detect(samples)
        assertEquals(2, chunks.size)
        val boundary = chunks[0].speechEndSample
        assertTrue("split at " + boundary, boundary in 5_500L * 16..6_500L * 16)
    }

    @Test
    fun adaptiveThresholdFollowsTheNoiseFloor() {
        // Quiet dialogue (amplitude 0.008 -> rms ~0.0057) is below the old
        // fixed 0.012 gate but must be detected when the room is quiet.
        val quiet = silence(1_000) + tone(800, amplitude = 0.008f) + silence(1_000)
        assertTrue("adaptive should catch quiet speech", detect(quiet).isNotEmpty())
        assertTrue("fixed threshold should miss it", detectFixed(quiet).isEmpty())
    }

    @Test
    fun adaptiveThresholdStaysWithinBounds() {
        assertEquals(
            VadSegmenter.MIN_THRESHOLD_ENERGY,
            VadSegmenter.adaptiveThreshold(List(100) { 0f }),
        )
        assertEquals(
            VadSegmenter.ENERGY_THRESHOLD,
            VadSegmenter.adaptiveThreshold(List(100) { 0.02f }),
        )
    }

    @Test
    fun realClipIfPresentSegmentsSaneAndFast() {
        // Optional check against a real 5:49 Chinese clip extracted with ffmpeg.
        // Skipped on machines without the file.
        val wav = File("D:\\字幕生成\\.tmp-videos\\clip1.wav")
        assumeTrue("real clip not present", wav.isFile)

        val started = System.currentTimeMillis()
        val chunks = WavReader(wav).use { VadSegmenter.detect(it) }
        val elapsed = System.currentTimeMillis() - started

        val speechMs = chunks.sumOf { it.speechEndSample - it.speechStartSample } * 1000 / 16_000
        println("REAL_CLIP chunks=" + chunks.size + " ms=" + elapsed + " speechSec=" + speechMs / 1000)

        val longest = chunks.maxOfOrNull { it.endSample - it.startSample } ?: 0
        assertTrue("VAD took too long: " + elapsed + " ms", elapsed < 3_000)
        assertTrue("no chunks", chunks.isNotEmpty())
        assertTrue(
            "longest chunk " + longest + " samples, chunks=" + chunks.size,
            // cap is 10 s of speech + 500 ms padding + one 100 ms frame
            longest <= 10_600L * 16,
        )
        assertTrue(
            "speech bounds outside padded bounds",
            chunks.all { it.speechStartSample >= it.startSample && it.speechEndSample <= it.endSample },
        )
        assertTrue("detected speech too short: " + speechMs + " ms", speechMs > 60_000)
    }

    @Test
    fun progressIsMonotonicAndEndsAtOne() {
        val reports = mutableListOf<Float>()
        val chunks = detect(tone(1_000) + silence(1_000)) { reports += it }
        assertTrue(chunks.isNotEmpty())
        for (i in 1 until reports.size) {
            assertTrue(reports[i] >= reports[i - 1])
        }
        assertEquals(1f, reports.last(), 0f)
    }

    @Test
    fun matchesTheShippedVadOnSeveralSignals() {
        // Regression guard: D1 moved this logic out of the engine verbatim.
        val signals = listOf(
            silence(2_000),
            tone(1_200),
            tone(800) + silence(1_000) + tone(800),
            silence(300) + tone(2_000) + silence(400) + tone(600),
            silence(500) + tone(100) + silence(500),
            tone(8_000) + silence(1_000) + tone(8_000),
        )
        for ((index, samples) in signals.withIndex()) {
            val expected = legacyDetect(samples)
            // Compare padded bounds with the shipped fixed threshold; that is
            // the part that must not drift during refactors.
            val actual = detectFixed(samples).map { it.startSample to it.endSample }
            assertEquals("signal #" + index, expected, actual)
        }
    }

    @Test
    fun mergerJoinsAcrossShortPauses() {
        val merged = AsrSegmentMerger.merge(
            listOf(
                AsrSegment(0, 1_000, "你好，"),
                AsrSegment(1_200, 2_000, "世界"),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals("你好，世界", merged[0].text)
        assertEquals(0L, merged[0].startMs)
        assertEquals(2_000L, merged[0].endMs)
    }

    @Test
    fun mergerKeepsWordsSeparatedInLatinText() {
        val merged = AsrSegmentMerger.merge(
            listOf(
                AsrSegment(0, 1_000, "Hello world."),
                AsrSegment(1_200, 2_000, "Today we test."),
            ),
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun mergerAddsSpaceBetweenLatinSegments() {
        // A short pause inside English speech used to produce "system.Today".
        // ASCII "." is not a sentence end in the shipped punctuation set, so
        // these two must be glued - with a space.
        val merged = AsrSegmentMerger.merge(
            listOf(
                AsrSegment(0, 1_000, "system."),
                AsrSegment(1_200, 2_000, "Today"),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals("system. Today", merged[0].text)
    }

    @Test
    fun mergerDoesNotInsertSpaceBetweenChineseSegments() {
        val joined = AsrSegmentMerger.merge(
            listOf(
                AsrSegment(0, 1_000, "字幕"),
                AsrSegment(1_200, 2_000, "系统"),
            ),
        )
        assertEquals("字幕系统", joined[0].text)
    }

    @Test
    fun mergerKeepsSentenceEndSeparate() {
        val merged = AsrSegmentMerger.merge(
            listOf(
                AsrSegment(0, 1_000, "你好。"),
                AsrSegment(1_200, 2_000, "世界"),
            ),
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun mergerRespectsGapAndSpanLimits() {
        assertEquals(
            2,
            AsrSegmentMerger.merge(
                listOf(
                    AsrSegment(0, 1_000, "a"),
                    AsrSegment(1_800, 2_500, "b"),
                ),
            ).size,
        )
        assertEquals(
            2,
            AsrSegmentMerger.merge(
                listOf(
                    AsrSegment(0, 15_000, "a"),
                    AsrSegment(15_500, 21_000, "b"),
                ),
            ).size,
        )
    }

    // ---- helpers ----

    private fun detect(samples: FloatArray, onProgress: (Float) -> Unit = {}) : List<SpeechChunk> {
        return detectWith(samples, null, onProgress)
    }

    private fun detectFixed(samples: FloatArray): List<SpeechChunk> {
        return detectWith(samples, VadSegmenter.ENERGY_THRESHOLD)
    }

    private fun detectWith(
        samples: FloatArray,
        threshold: Float?,
        onProgress: (Float) -> Unit = {},
    ): List<SpeechChunk> {
        val file = writeWav(samples)
        try {
            return WavReader(file).use { VadSegmenter.detect(it, onProgress, threshold) }
        } finally {
            file.delete()
        }
    }

    private fun writeWav(samples: FloatArray): File {
        val file = File.createTempFile("subflow-vad", ".wav")
        file.deleteOnExit()
        val writer = WavWriter(file, 16_000)
        writer.write(samples)
        writer.close()
        return file
    }

    private inline fun File.useFile(block: (File) -> Unit) {
        try {
            block(this)
        } finally {
            delete()
        }
    }

    private fun silence(ms: Int): FloatArray = FloatArray(16_000 * ms / 1_000)

    private fun tone(ms: Int, amplitude: Float = 0.3f): FloatArray {
        val count = 16_000 * ms / 1_000
        return FloatArray(count) { i ->
            (amplitude * sin(2.0 * PI * 220.0 * i / 16_000.0)).toFloat()
        }
    }

    /** Verbatim copy of the 0.2.1 segmentation loop, as a reference oracle. */
    private fun legacyDetect(samples: FloatArray): List<Pair<Long, Long>> {
        val file = writeWav(samples)
        try {
            WavReader(file).use { wav ->
                val totalSamples = wav.dataBytes / (2L * wav.channels)
                if (totalSamples <= 0) return emptyList()
                val frameSamples = maxOf(400, wav.sampleRate / 10)
                val silenceFramesToClose = 6
                val preRollSamples = (wav.sampleRate * 0.2).toLong()
                val postRollSamples = (wav.sampleRate * 0.3).toLong()
                val minSegmentSamples = (wav.sampleRate * 0.35).toLong()
                val maxSegmentSamples = (wav.sampleRate * 25).toLong()

                val chunks = mutableListOf<Pair<Long, Long>>()
                var cursor = 0L
                var speechStart = -1L
                var lastSpeechEnd = -1L
                var silenceFrames = 0

                fun closeSegment(endSample: Long) {
                    if (speechStart < 0) return
                    val start = (speechStart - preRollSamples).coerceAtLeast(0)
                    val end = (endSample + postRollSamples).coerceAtMost(totalSamples)
                    if (end - start < minSegmentSamples) {
                        speechStart = -1
                        lastSpeechEnd = -1
                        silenceFrames = 0
                        return
                    }
                    chunks += start to end
                    speechStart = -1
                    lastSpeechEnd = -1
                    silenceFrames = 0
                }

                while (cursor < totalSamples) {
                    val frame = wav.read(cursor, frameSamples)
                    if (frame.isEmpty()) break
                    var sum = 0f
                    for (sample in frame) sum += sample * sample
                    val speaking = sqrt(sum / frame.size) > 0.012f

                    if (speaking) {
                        if (speechStart < 0) speechStart = cursor
                        lastSpeechEnd = cursor + frame.size
                        silenceFrames = 0
                        if (lastSpeechEnd - speechStart > maxSegmentSamples) {
                            closeSegment(lastSpeechEnd)
                        }
                    } else if (speechStart >= 0) {
                        silenceFrames++
                        if (silenceFrames >= silenceFramesToClose) {
                            closeSegment(lastSpeechEnd)
                        }
                    }

                    cursor += frame.size
                }
                if (speechStart >= 0) {
                    closeSegment(if (lastSpeechEnd > 0) lastSpeechEnd else totalSamples)
                }
                return chunks
            }
        } finally {
            file.delete()
        }
    }
}
