package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrCueBuilderTest {

    @Test
    fun keepsTwoLineSentenceInOneCue() {
        val text = "对我做了介绍啊那么我想说的是呢大家如果对我的研究感兴趣呢嗯"
        val cues = AsrCueBuilder.build(
            listOf(AsrSegment(0, 5_000, text)),
            maxWidth = 36,
        )
        assertEquals(1, cues.size)
        assertEquals(text + "。", cues[0].text)
        assertEquals(0L, cues[0].startMs)
        assertEquals(5_000L, cues[0].endMs)
    }

    @Test
    fun splitsLongTextAndKeepsOrder() {
        val text = "第一句话。".repeat(8)
        val cues = AsrCueBuilder.build(
            listOf(AsrSegment(1_000, 10_000, text)),
            maxWidth = 24,
        )
        assertTrue(cues.size > 1)
        for (i in 1 until cues.size) {
            assertTrue(cues[i].startMs >= cues[i - 1].startMs)
            assertTrue(cues[i].endMs >= cues[i].startMs)
        }
        assertTrue(cues.all { it.text.isNotBlank() })
    }

    @Test
    fun appendsEnglishStopToUnpunctuatedLatin() {
        val cues = AsrCueBuilder.build(listOf(AsrSegment(0, 2_000, "hello world")))
        assertEquals(1, cues.size)
        assertEquals("hello world.", cues[0].text)
    }

    @Test
    fun splitsEnglishSentencesAtPeriod() {
        val cues = AsrCueBuilder.build(
            listOf(AsrSegment(0, 6_000, "I am too old. I am too tired.")),
            maxWidth = 80,
        )
        assertEquals(2, cues.size)
        assertEquals("I am too old.", cues[0].text)
        assertEquals("I am too tired.", cues[1].text)
    }

    @Test
    fun doesNotSplitAbbreviationsOrDecimals() {
        val cues = AsrCueBuilder.build(
            listOf(AsrSegment(0, 6_000, "Mr. Smith paid 3.5 dollars. He left.")),
            maxWidth = 80,
        )
        assertEquals(2, cues.size)
        assertEquals("Mr. Smith paid 3.5 dollars.", cues[0].text)
        assertEquals("He left.", cues[1].text)
    }

    @Test
    fun capsCueDurationEvenWithoutPunctuation() {
        val cues = AsrCueBuilder.build(
            listOf(
                AsrSegment(
                    0,
                    12_000,
                    "this is a fairly long sentence without any punctuation and enough words to split again and again",
                ),
            ),
            maxWidth = 200,
        )
        assertTrue("expected more than one cue", cues.size >= 2)
        assertTrue(
            "cue exceeds max duration: " + cues.map { it.endMs - it.startMs },
            cues.all { it.endMs - it.startMs <= 10_000 },
        )
    }

    @Test
    fun splitsEnglishQuestionAndExclamation() {
        val cues = AsrCueBuilder.build(
            listOf(AsrSegment(0, 5_000, "Why are you here? I don't know!")),
            maxWidth = 80,
        )
        assertEquals(2, cues.size)
        assertEquals("Why are you here?", cues[0].text)
        assertEquals("I don't know!", cues[1].text)
    }

    @Test
    fun keepsExistingLatinPunctuation() {
        val cues = AsrCueBuilder.build(listOf(AsrSegment(0, 2_000, "Are you ready?")))
        assertEquals("Are you ready?", cues[0].text)
    }

    @Test
    fun appendsStopToChinese() {
        val cues = AsrCueBuilder.build(listOf(AsrSegment(0, 2_000, "你好世界")))
        assertEquals("你好世界。", cues[0].text)
    }

    @Test
    fun ignoresPunctuationOnlySegments() {
        // Music/noise sometimes comes back as a bare "。" and used to render
        // as a lonely full stop before the first line of dialogue.
        val cues = AsrCueBuilder.build(
            listOf(
                AsrSegment(0, 1_000, "。"),
                AsrSegment(1_000, 2_000, "？"),
                AsrSegment(2_000, 3_000, "你好"),
            ),
        )
        assertEquals(1, cues.size)
        assertEquals("你好。", cues[0].text)
    }

    @Test
    fun ignoresBlankSegments() {
        val cues = AsrCueBuilder.build(listOf(AsrSegment(0, 2_000, "   ")))
        assertTrue(cues.isEmpty())
    }
}
