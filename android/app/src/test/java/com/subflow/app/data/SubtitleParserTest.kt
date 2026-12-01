package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun parsesBasicSrt() {
        val raw = "1\n" +
            "00:00:01,000 --> 00:00:03,500\n" +
            "你好，世界。\n" +
            "\n" +
            "2\n" +
            "00:00:04,000 --> 00:00:05,200\n" +
            "第二条字幕\n"

        val cues = SubtitleParser.parse(raw)

        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("你好，世界。", cues[0].text)
        assertEquals(4_000L, cues[1].startMs)
    }

    @Test
    fun handlesBomCrlfAndTags() {
        val raw = "\uFEFF1\r\n" +
            "00:00:00.500 --> 00:00:02.000\r\n" +
            "<i>Hello</i> {\\an8}world\r\n\r\n"

        val cues = SubtitleParser.parse(raw)

        assertEquals(1, cues.size)
        assertEquals(500L, cues[0].startMs)
        assertEquals("Hello world", cues[0].text)
    }

    @Test
    fun skipsInvalidBlocks() {
        val raw = "not a cue\n\n" +
            "1\n" +
            "00:00:01,000 --> 00:00:00,500\n" +
            "end before start\n\n" +
            "2\n" +
            "00:00:02,000 --> 00:00:03,000\n" +
            "valid\n"
        val cues = SubtitleParser.parse(raw)
        assertEquals(1, cues.size)
        assertEquals("valid", cues[0].text)
    }

    @Test
    fun findsCueAtPosition() {
        val cues = listOf(
            SubtitleCue(1_000, 2_000, "a"),
            SubtitleCue(3_000, 4_500, "b"),
        )
        assertNull(SubtitleParser.findCue(cues, 500))
        assertEquals("a", SubtitleParser.findCue(cues, 1_500)?.text)
        assertNull(SubtitleParser.findCue(cues, 2_000))
        assertEquals("b", SubtitleParser.findCue(cues, 4_499)?.text)
        assertNull(SubtitleParser.findCue(cues, 5_000))
    }

    @Test
    fun parsesDotMillisecondsAndShortFraction() {
        val raw = "1\n00:01:02.5 --> 00:01:03.25\n test \n"
        val cues = SubtitleParser.parse(raw)
        assertEquals(1, cues.size)
        assertEquals(62_500L, cues[0].startMs)
        assertEquals(63_250L, cues[0].endMs)
        assertTrue(cues[0].text.contains("test"))
    }

    @Test
    fun parsesAssDialogueWithTagsAndCommas() {
        val raw = """
            [Script Info]
            ScriptType: v4.00+

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.50,0:00:03.20,Default,,0,0,0,,{\an8}你好，世界
            Dialogue: 0,0:00:04.00,0:00:05.75,Default,,0,0,0,,第一行\N第二行, 带逗号
            Comment: 0,0:00:06.00,0:00:07.00,Default,,0,0,0,,不要
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(2, cues.size)
        assertEquals(1_500L, cues[0].startMs)
        assertEquals(3_200L, cues[0].endMs)
        assertEquals("你好，世界", cues[0].text)
        assertEquals("第一行\n第二行, 带逗号", cues[1].text)
    }

    @Test
    fun parsesWebVttWithSettingsEntitiesAndShortTimestamps() {
        val raw = """
            WEBVTT

            00:01.000 --> 00:03.500 align:start position:10%
            <v Roger>Hello &amp; welcome

            cue-2
            00:00:04.000 --> 00:00:05.000
            <i>Second</i> &lt;line&gt;
        """.trimIndent()

        val cues = SubtitleParser.parse(raw)

        assertEquals(2, cues.size)
        assertEquals(1_000L, cues[0].startMs)
        assertEquals(3_500L, cues[0].endMs)
        assertEquals("Hello & welcome", cues[0].text)
        assertEquals(4_000L, cues[1].startMs)
        assertEquals("Second <line>", cues[1].text)
    }

    @Test
    fun parsesVttWithHours() {
        val raw = "WEBVTT\n\n01:02:03.250 --> 01:02:04.500\n字幕\n"
        val cues = SubtitleParser.parse(raw)
        assertEquals(1, cues.size)
        assertEquals(3_723_250L, cues[0].startMs)
        assertEquals(3_724_500L, cues[0].endMs)
    }
}
