package com.subflow.app.data

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTextDecoderTest {

    @Test
    fun decodesPlainUtf8() {
        val text = "你好，世界。"
        assertEquals(text, SubtitleTextDecoder.decode(text.toByteArray(StandardCharsets.UTF_8)))
    }

    @Test
    fun decodesUtf8Bom() {
        val text = "1\n00:00:01,000 --> 00:00:02,000\n你好\n"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            text.toByteArray(StandardCharsets.UTF_8)
        assertEquals(text, SubtitleTextDecoder.decode(bytes))
    }

    @Test
    fun decodesUtf16LeWithBom() {
        val text = "中文字幕测试"
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            text.toByteArray(Charset.forName("UTF-16LE"))
        assertEquals(text, SubtitleTextDecoder.decode(bytes))
    }

    @Test
    fun decodesUtf16LeWithoutBom() {
        val text = "Hello 世界"
        val bytes = text.toByteArray(Charset.forName("UTF-16LE"))
        assertEquals(text, SubtitleTextDecoder.decode(bytes))
    }

    @Test
    fun decodesGb18030Chinese() {
        val text = "这是中文字幕，我们说的是国语。"
        val bytes = text.toByteArray(Charset.forName("GB18030"))
        assertEquals(text, SubtitleTextDecoder.decode(bytes))
    }

    @Test
    fun decodesShiftJisJapanese() {
        val text = "こんにちは、世界。これは日本語の字幕です。"
        val bytes = text.toByteArray(Charset.forName("Shift_JIS"))
        assertEquals(text, SubtitleTextDecoder.decode(bytes))
    }

    @Test
    fun decodesBig5TraditionalChinese() {
        val text = "你好，世界。這是一個測試。"
        val bytes = text.toByteArray(Charset.forName("Big5"))
        val decoded = SubtitleTextDecoder.decode(bytes)
        assertEquals(text, decoded)
    }

    @Test
    fun toleratesEmptyInput() {
        assertTrue(SubtitleTextDecoder.decode(ByteArray(0)).isEmpty())
    }
}
