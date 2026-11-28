package com.subflow.app.data

import kotlin.math.sqrt

/**
 * A speech region.
 *
 * [startSample]/[endSample] include pre/post roll and are what the recognizer
 * hears; [speechStartSample]/[speechEndSample] are the actual speech bounds and
 * are what subtitles must be timed to. Using the padded bounds for display made
 * every subtitle appear 200 ms before the voice.
 */
data class SpeechChunk(
    val startSample: Long,
    val endSample: Long,
    val speechStartSample: Long,
    val speechEndSample: Long,
) {
    fun startMs(sampleRate: Int): Long = startSample * 1000L / sampleRate
    fun endMs(sampleRate: Int): Long = endSample * 1000L / sampleRate
    fun speechStartMs(sampleRate: Int): Long = speechStartSample * 1000L / sampleRate
    fun speechEndMs(sampleRate: Int): Long = speechEndSample * 1000L / sampleRate
}

/**
 * Energy-based voice activity detection.
 *
 * The threshold adapts to the recording: a fixed 0.012 dropped whole quiet
 * sentences in real videos (about 21 s of speech in a 5:49 clip), so the floor
 * is estimated from the quietest 5% of frames and multiplied by 3, clamped to
 * [MIN_THRESHOLD_ENERGY]..[ENERGY_THRESHOLD]. It can only become more sensitive
 * than the shipped 0.012, never less.
 */
object VadSegmenter {

    /** The fixed threshold 0.2.1 used; now the upper bound of the adaptive one. */
    const val ENERGY_THRESHOLD = 0.012f
    const val MIN_THRESHOLD_ENERGY = 0.005f

    const val FRAME_MS = 100
    const val SILENCE_FRAMES_TO_CLOSE = 6
    const val PRE_ROLL_MS = 200.0
    const val POST_ROLL_MS = 300.0
    const val MIN_SEGMENT_MS = 350.0

    /**
     * Longest single recognition window. Longer speech is split at a quiet
     * point: one 25 s window containing several speakers makes both ASR and
     * translation fall apart (measured on an anime clip).
     */
    const val MAX_SEGMENT_MS = 10_000.0
    private const val MIN_SPLIT_PART_MS = 900.0

    /** Extra time a subtitle stays after speech ends, to avoid clipping tails. */
    const val CUE_TAIL_MS = 120L

    fun detect(
        wav: WavReader,
        onProgress: (Float) -> Unit = {},
        /** Overrides the adaptive threshold; used by tests. */
        threshold: Float? = null,
    ): List<SpeechChunk> {
        val totalSamples = wav.dataBytes / (2L * wav.channels)
        if (totalSamples <= 0) return emptyList()

        val frameSamples = maxOf(400, wav.sampleRate / 10)
        val preRoll = (wav.sampleRate * PRE_ROLL_MS / 1000.0).toLong()
        val postRoll = (wav.sampleRate * POST_ROLL_MS / 1000.0).toLong()
        val minSegment = (wav.sampleRate * MIN_SEGMENT_MS / 1000.0).toLong()

        // Pass 1: frame energies. 30 minutes of audio is ~18k floats.
        val energies = ArrayList<Float>((totalSamples / frameSamples + 1).toInt())
        var cursor = 0L
        var lastReported = -1
        while (cursor < totalSamples) {
            val frame = wav.read(cursor, frameSamples)
            if (frame.isEmpty()) break
            energies += rms(frame)
            cursor += frame.size
            val progress = (cursor * 100 / totalSamples).toInt()
            if (progress != lastReported) {
                lastReported = progress
                onProgress(progress / 100f)
            }
        }
        if (energies.isEmpty()) return emptyList()

        val gate = threshold ?: adaptiveThreshold(energies)

        // Pass 2: speech runs. 600 ms of silence closes a run; longer runs are
        // split at their quietest stretch instead of an arbitrary cut.
        val runs = mutableListOf<IntRange>()
        var runStart = -1
        var lastSpeechFrame = -1
        var silenceFrames = 0
        for ((index, energy) in energies.withIndex()) {
            if (energy > gate) {
                if (runStart < 0) runStart = index
                lastSpeechFrame = index
                silenceFrames = 0
            } else if (runStart >= 0) {
                silenceFrames++
                if (silenceFrames >= SILENCE_FRAMES_TO_CLOSE) {
                    runs += runStart..lastSpeechFrame
                    runStart = -1
                    silenceFrames = 0
                }
            }
        }
        if (runStart >= 0) runs += runStart..lastSpeechFrame

        val maxFrames = (MAX_SEGMENT_MS / FRAME_MS).toInt()
        val minPartFrames = (MIN_SPLIT_PART_MS / FRAME_MS).toInt()
        val parts = mutableListOf<IntRange>()
        val queue = ArrayDeque<IntRange>()
        queue.addAll(runs)
        while (queue.isNotEmpty()) {
            val run = queue.removeFirst()
            val length = run.last - run.first + 1
            if (length <= maxFrames) {
                parts += run
                continue
            }
            val split = chooseSplit(energies, run, minPartFrames)
            val left = run.first..(split - 1)
            val right = split..run.last
            if (left.count() < minPartFrames || right.count() < minPartFrames) {
                parts += run
                continue
            }
            queue.addFirst(right)
            queue.addFirst(left)
        }
        parts.sortBy { it.first }

        val chunks = mutableListOf<SpeechChunk>()
        for (run in parts) {
            val speechStart = run.first.toLong() * frameSamples
            val speechEnd = ((run.last + 1).toLong() * frameSamples).coerceAtMost(totalSamples)
            val start = (speechStart - preRoll).coerceAtLeast(0)
            val end = (speechEnd + postRoll).coerceAtMost(totalSamples)
            if (end - start < minSegment) continue
            chunks += SpeechChunk(
                startSample = start,
                endSample = end,
                speechStartSample = speechStart,
                speechEndSample = speechEnd,
            )
        }
        onProgress(1f)
        return chunks
    }

    /**
     * Picks the split point inside a too-long run: the centre of the longest
     * stretch that is quiet relative to the run itself (the absolute gate
     * cannot help here, every frame in the run is above it).
     */
    private fun chooseSplit(energies: List<Float>, run: IntRange, minPartFrames: Int): Int {
        val from = run.first + minPartFrames
        val to = run.last - minPartFrames
        if (to <= from) return (run.first + run.last + 1) / 2

        val window = (from..to).map { energies[it] }.sorted()
        val localGate = window[(window.size * 0.3f).toInt().coerceIn(0, window.lastIndex)]

        var bestStart = -1
        var bestLen = 0
        var current = -1
        for (i in from..to) {
            if (energies[i] <= localGate) {
                if (current < 0) current = i
            } else if (current >= 0) {
                val len = i - current
                if (len > bestLen) {
                    bestLen = len
                    bestStart = current
                }
                current = -1
            }
        }
        if (current >= 0) {
            val len = to - current + 1
            if (len > bestLen) {
                bestLen = len
                bestStart = current
            }
        }
        if (bestLen >= 2) return bestStart + bestLen / 2

        var minIndex = from
        for (i in from..to) if (energies[i] < energies[minIndex]) minIndex = i
        return minIndex
    }

    /**
     * Noise floor from the quietest 5% of frames. Multiplying by 3 keeps
     * breathing and room noise out while letting quiet dialogue through.
     */
    fun adaptiveThreshold(energies: List<Float>): Float {
        if (energies.isEmpty()) return ENERGY_THRESHOLD
        val sorted = energies.toFloatArray()
        sorted.sort()
        val index = (sorted.size * 0.05f).toInt().coerceIn(0, sorted.lastIndex)
        return (sorted[index] * 3f).coerceIn(MIN_THRESHOLD_ENERGY, ENERGY_THRESHOLD)
    }

    private fun rms(samples: FloatArray): Float {
        if (samples.isEmpty()) return 0f
        var sum = 0f
        for (sample in samples) sum += sample * sample
        return sqrt(sum / samples.size)
    }
}

/**
 * Joins adjacent recognized segments when the pause between them is too short
 * to be a real sentence break, or when the same utterance was split by VAD.
 * A segment ending in sentence punctuation is never joined.
 */
object AsrSegmentMerger {

    private val sentenceEnd = setOf('。', '！', '？', '!', '?', '；', ';')

    fun merge(
        segments: List<AsrSegment>,
        maxGapMs: Long = 700L,
        maxSpanMs: Long = 20_000L,
    ): List<AsrSegment> {
        if (segments.isEmpty()) return segments
        val merged = mutableListOf<AsrSegment>()
        for (segment in segments) {
            val previous = merged.lastOrNull()
            if (previous != null &&
                segment.startMs - previous.endMs < maxGapMs &&
                segment.endMs - previous.startMs < maxSpanMs &&
                previous.text.lastOrNull() !in sentenceEnd
            ) {
                merged[merged.lastIndex] = previous.copy(
                    endMs = segment.endMs,
                    text = joinText(previous.text, segment.text),
                )
            } else {
                merged += segment
            }
        }
        return merged
    }

    /**
     * Chinese has no word separator, so punctuation-free Chinese can be glued.
     * Latin/kana/hangul text needs a space, otherwise two recognition results
     * join into something like "system.Today".
     */
    private fun joinText(left: String, right: String): String {
        if (left.isEmpty()) return right
        if (right.isEmpty()) return left
        val glue = !left.last().isCjk() && !right.first().isCjk() && !left.endsWith(" ")
        return if (glue) left + " " + right else left + right
    }
}

/** True for Han, kana and hangul: scripts that do not need a word space. */
internal fun Char.isCjk(): Boolean {
    return this in '\u3400'..'\u4dbf' ||
        this in '\u4e00'..'\u9fff' ||
        this in '\u3040'..'\u30ff' ||
        this in '\uac00'..'\ud7af'
}
