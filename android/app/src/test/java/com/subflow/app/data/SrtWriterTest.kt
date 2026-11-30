package com.subflow.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class SrtWriterTest {

    @Test
    fun writesSrtAndSuggestedName() {
        val cues = listOf(
            SubtitleCue(0, 1_500, "你好", "你好"),
            SubtitleCue(2_000, 3_250, "世界", "世界"),
        )
        val output = ByteArrayOutputStream()
        SrtWriter.write(cues, output, SubtitleDisplayMode.TRANSLATION)
        val text = output.toString("UTF-8")
        assertTrue(text.startsWith("1\n00:00:00,000 --> 00:00:01,500\n你好"))
        assertTrue(text.contains("2\n00:00:02,000 --> 00:00:03,250\n世界"))
        assertEquals("movie.zh.srt", SrtWriter.suggestedName("movie.mp4"))
    }

    @Test
    fun writesSourceAndBilingualModes() {
        val cues = listOf(SubtitleCue(0, 1_000, "hello", "你好"))
        val source = ByteArrayOutputStream()
        SrtWriter.write(cues, source, SubtitleDisplayMode.SOURCE)
        assertTrue(source.toString("UTF-8").contains("\nhello\n"))
        assertTrue(!source.toString("UTF-8").contains("你好"))

        val bilingual = ByteArrayOutputStream()
        SrtWriter.write(cues, bilingual, SubtitleDisplayMode.BILINGUAL)
        assertTrue(bilingual.toString("UTF-8").contains("hello\n你好"))
        assertEquals("movie.orig.srt", SrtWriter.suggestedName("movie.mp4", SubtitleDisplayMode.SOURCE))
        assertEquals(
            "movie.bilingual.srt",
            SrtWriter.suggestedName("movie.mp4", SubtitleDisplayMode.BILINGUAL),
        )
    }
}
