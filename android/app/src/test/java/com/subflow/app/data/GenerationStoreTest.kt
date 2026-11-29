package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GenerationStoreTest {

    private fun checkpoint() = GenerationCheckpoint(
        uri = "content://media/external/video/media/42",
        videoName = "第01集.mp4",
        audioOnly = false,
        language = "JA",
        wavPath = "/cache/asr_abc.wav",
        doneChunks = 7,
        totalChunks = 20,
        segments = listOf(
            AsrSegment(0, 1_000, "こんにちは", AsrLanguage.JA),
            AsrSegment(1_000, 2_000, "さようなら"),
        ),
        updatedAt = 1_700_000_000_000,
    )

    @Test
    fun roundTripsThroughJson() {
        val restored = GenerationStore.decode(GenerationStore.encode(checkpoint()))
        assertEquals(checkpoint(), restored)
    }

    @Test
    fun ignoresBrokenOrEmptyJson() {
        assertNull(GenerationStore.decode(null))
        assertNull(GenerationStore.decode(""))
        assertNull(GenerationStore.decode("not json"))
    }

    @Test
    fun keepsLanguageNullWhenUnknown() {
        val restored = GenerationStore.decode(GenerationStore.encode(checkpoint()))
        assertNull(restored!!.segments[1].lang)
    }
}
