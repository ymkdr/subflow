package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTimingTest {

    private fun cue(start: Long, end: Long, text: String = "hello") =
        SubtitleCue(start, end, text)

    @Test
    fun shiftsAllCuesAndClampsAtZero() {
        val cues = listOf(cue(1_000, 2_000), cue(3_000, 4_000))
        val moved = SubtitleTiming.shiftAll(cues, 500)
        assertEquals(1_500L, moved[0].startMs)
        assertEquals(2_500L, moved[0].endMs)

        val back = SubtitleTiming.shiftAll(cues, -5_000)
        assertEquals(0L, back[0].startMs)
        assertEquals(1_000L, back[0].endMs)
        assertEquals(2_000L, back[1].startMs)
    }

    @Test
    fun startAndEndNeverInvertOrBecomeTooShort() {
        val original = cue(1_000, 2_000)
        assertEquals(1_700L, SubtitleTiming.shiftStart(original, 5_000).startMs)
        assertEquals(1_300L, SubtitleTiming.shiftEnd(original, -5_000).endMs)
        assertEquals(original, SubtitleTiming.startAt(original, 2_500))
        assertEquals(original, SubtitleTiming.endAt(original, 0))
    }

    @Test
    fun playheadSetsBounds() {
        val original = cue(1_000, 3_000)
        assertEquals(1_500L, SubtitleTiming.startAt(original, 1_500).startMs)
        assertEquals(2_500L, SubtitleTiming.endAt(original, 2_500).endMs)
    }

    @Test
    fun splitsCueAtPlayheadAndKeepsBothTexts() {
        val original = SubtitleCue(0, 4_000, "Hello world again", "你好世界")
        val parts = SubtitleTiming.splitAt(original, 2_000)
        assertTrue(parts != null)
        assertEquals(2_000L, parts!!.first.endMs)
        assertEquals(2_000L, parts.second.startMs)
        assertEquals("Hello world again", parts.first.text + " " + parts.second.text)
        assertEquals("你好世界", parts.first.translation!! + parts.second.translation!!)
    }

    @Test
    fun refusesSplitTooCloseToEdges() {
        val original = SubtitleCue(0, 1_000, "Hello world")
        assertNull(SubtitleTiming.splitAt(original, 100))
        assertNull(SubtitleTiming.splitAt(original, 950))
    }

    @Test
    fun mergesTextAndTranslation() {
        val first = SubtitleCue(0, 1_000, "Hello", "你好")
        val second = SubtitleCue(1_000, 2_000, "world", "世界")
        val merged = SubtitleTiming.mergeWithNext(first, second)
        assertEquals(0L, merged.startMs)
        assertEquals(2_000L, merged.endMs)
        assertEquals("Hello world", merged.text)
        assertEquals("你好世界", merged.translation)
    }

    @Test
    fun editStoreOnlyAppliesToTheSameSource() {
        val key = "content://video/1"
        val source = listOf(cue(0, 1_000))
        val edited = listOf(cue(0, 1_500))
        SubtitleEditStore.save(key, source, edited)
        assertEquals(edited, SubtitleEditStore.editedFor(key, source))
        assertNull(SubtitleEditStore.editedFor(key, listOf(cue(0, 2_000))))
        SubtitleEditStore.clear(key)
        assertNull(SubtitleEditStore.editedFor(key, source))
        assertTrue(true)
    }
}
