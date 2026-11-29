package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SileroChunkMapperTest {

    @Test
    fun addsRecognitionPaddingButKeepsSpeechBounds() {
        // 0.25 s of speech starting at 1.0 s in a 3 s file.
        val chunks = SileroChunkMapper.toChunks(
            raw = listOf(RawSpeechSegment(startSample = 16_000, sampleCount = 4_000)),
            sampleRate = 16_000,
            totalSamples = 48_000,
        )
        assertEquals(1, chunks.size)
        val chunk = chunks.single()
        assertEquals(12_800L, chunk.startSample) // 200 ms pre-roll
        assertEquals(16_000L, chunk.speechStartSample)
        assertEquals(20_000L, chunk.speechEndSample)
        assertEquals(24_800L, chunk.endSample) // 300 ms post-roll
    }

    @Test
    fun clampsAtFileBoundaries() {
        val chunks = SileroChunkMapper.toChunks(
            raw = listOf(RawSpeechSegment(startSample = 0, sampleCount = 16_000)),
            sampleRate = 16_000,
            totalSamples = 16_000,
        )
        assertEquals(0L, chunks.single().startSample)
        assertEquals(16_000L, chunks.single().endSample)
    }

    @Test
    fun dropsSegmentsTooShortToBeSpeech() {
        // 100 ms of speech is below the 250 ms floor and too short to subtitle.
        val chunks = SileroChunkMapper.toChunks(
            raw = listOf(RawSpeechSegment(startSample = 8_000, sampleCount = 1_600)),
            sampleRate = 16_000,
            totalSamples = 48_000,
        )
        assertTrue(chunks.isEmpty())
    }

    @Test
    fun ignoresEmptyOrInvalidInput() {
        assertTrue(SileroChunkMapper.toChunks(emptyList(), 16_000, 48_000).isEmpty())
        assertTrue(SileroChunkMapper.toChunks(listOf(RawSpeechSegment(0, 0)), 16_000, 48_000).isEmpty())
        assertTrue(SileroChunkMapper.toChunks(listOf(RawSpeechSegment(0, 100)), 0, 48_000).isEmpty())
    }

    @Test
    fun sortsSegmentsThatArriveOutOfOrder() {
        val chunks = SileroChunkMapper.toChunks(
            raw = listOf(
                RawSpeechSegment(startSample = 32_000, sampleCount = 8_000),
                RawSpeechSegment(startSample = 8_000, sampleCount = 8_000),
            ),
            sampleRate = 16_000,
            totalSamples = 48_000,
        )
        assertEquals(2, chunks.size)
        assertTrue(chunks[0].speechStartSample < chunks[1].speechStartSample)
    }
}
