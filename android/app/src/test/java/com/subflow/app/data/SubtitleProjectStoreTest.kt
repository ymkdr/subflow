package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleProjectStoreTest {

    @Test
    fun roundTripsCuesAndTranslation() {
        val cues = listOf(
            SubtitleCue(0, 1_000, "こんにちは", "你好"),
            SubtitleCue(1_200, 2_000, "world"),
        )
        val raw = SubtitleProjectStore.encode("content://video/1", "demo.mp4", cues, 123L)
        val restored = SubtitleProjectStore.decode(raw)
        assertEquals("content://video/1", restored.uri)
        assertEquals("demo.mp4", restored.name)
        assertEquals(2, restored.cues.size)
        assertEquals("你好", restored.cues[0].translation)
        assertEquals(null, restored.cues[1].translation)
        assertEquals(123L, restored.updatedAt)
    }
}
