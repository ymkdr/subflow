package com.subflow.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class OpusMtTokenizerTest {

    private val tiny: OpusMtTokenizer by lazy {
        OpusMtTokenizer.fromJson(
            File("src/test/resources/opus_tokenizer_tiny.json").readText(),
        )
    }

    @Test
    fun picksHighestScoringPieces() {
        // ▁こんにちは / 。 / 今日 / は / いい / 天気 / です / ね / 。
        val expected = intArrayOf(2, 5, 7, 8, 9, 10, 11, 12, 5)
        assertArrayEquals(expected, tiny.encode("こんにちは。今日はいい天気ですね。"))
    }

    @Test
    fun decodesBackToText() {
        val ids = tiny.encode("今日はいい天気ですね。")
        assertEquals("今日はいい天気ですね。", tiny.decode(ids))
    }

    @Test
    fun spacesBecomeMetaspace() {
        val ids = tiny.encode("今日 は")
        // ▁今日 / ▁ is not in the tiny vocab, so the space pieces out separately.
        assertEquals(6, ids.first())
    }

    /**
     * Optional check against the real tokenizer.json: set -Dopus.tokenizer=<path>.
     * It is skipped when the model file is not available (it is downloaded, not
     * committed).
     */
    @Test
    fun matchesSentencePieceOnRealModel() {
        val path = System.getenv("OPUS_TOKENIZER") ?: System.getProperty("opus.tokenizer")
        assumeTrue(path != null && File(path).isFile)
        val real = OpusMtTokenizer.fromJson(File(path!!).readText())
        val ids = real.encode("こんにちは、今日はいい天気ですね。")
        assertArrayEquals(
            intArrayOf(5966, 15168, 3754, 18, 370, 11307, 74, 207, 5832),
            ids,
        )
    }
}
