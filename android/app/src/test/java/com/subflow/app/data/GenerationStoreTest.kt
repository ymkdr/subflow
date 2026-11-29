package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    fun keepsIdentityFields() {
        val withIdentity = checkpoint().copy(sizeBytes = 11_152_112, lastModified = 1_700_000_123)
        val restored = GenerationStore.decode(GenerationStore.encode(withIdentity))
        assertEquals(11_152_112L, restored!!.sizeBytes)
        assertEquals(1_700_000_123L, restored.lastModified)
    }

    @Test
    fun readsOldJsonWithoutIdentity() {
        val raw = GenerationStore.encode(checkpoint()).replace(",\"sizeBytes\":0", "").replace(",\"lastModified\":0", "")
        val restored = GenerationStore.decode(raw)
        assertEquals(0L, restored!!.sizeBytes)
        assertEquals(0L, restored.lastModified)
    }

    @Test
    fun unknownIdentityDoesNotBlockMatch() {
        val unknown = MediaIdentity(0L, 0L)
        val known = MediaIdentity(100L, 200L)
        assertTrue(MediaIdentityReader.matches(unknown, known))
        assertTrue(MediaIdentityReader.matches(known, unknown))
        assertFalse(MediaIdentityReader.matches(known, MediaIdentity(101L, 200L)))
        assertFalse(MediaIdentityReader.matches(known, MediaIdentity(100L, 201L)))
    }

    @Test
    fun keepsVadModeAcrossRestart() {
        val strong = checkpoint().copy(vadMode = VadMode.STRONG_BGM.name)
        val restored = GenerationStore.decode(GenerationStore.encode(strong))
        assertEquals(VadMode.STRONG_BGM.name, restored!!.vadMode)
    }

    @Test
    fun oldCheckpointWithoutVadModeDefaultsToEnergy() {
        val raw = GenerationStore.encode(checkpoint()).replace(",\"vadMode\":\"ENERGY\"", "")
        val restored = GenerationStore.decode(raw)
        assertEquals(VadMode.ENERGY.name, restored!!.vadMode)
    }

    @Test
    fun keepsLanguageNullWhenUnknown() {
        val restored = GenerationStore.decode(GenerationStore.encode(checkpoint()))
        assertNull(restored!!.segments[1].lang)
    }
}
