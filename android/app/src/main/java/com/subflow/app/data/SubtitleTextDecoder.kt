package com.subflow.app.data

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * SF-B32: text subtitle decoding.
 *
 * Order: BOM -> UTF-16 without BOM -> strict UTF-8 -> GB18030 / Shift_JIS /
 * Big5 scored by decoded text. Most files are UTF-8; old Chinese fansub files
 * are often GB18030, older Japanese ones Shift_JIS, and Taiwanese ones Big5.
 */
object SubtitleTextDecoder {

    fun decode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""

        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }

        // UTF-16 without BOM: subtitle text is mostly ASCII + CJK, so one of the
        // byte positions is dominated by zeros.
        if (bytes.size >= 8) {
            val sample = minOf(bytes.size, 512)
            var evenZero = 0
            var oddZero = 0
            for (i in 0 until sample) {
                if (bytes[i] == 0.toByte()) {
                    if (i % 2 == 0) evenZero++ else oddZero++
                }
            }
            val half = sample / 2
            if (oddZero > half / 2 && evenZero < half / 8) {
                return String(bytes, Charset.forName("UTF-16LE"))
            }
            if (evenZero > half / 2 && oddZero < half / 8) {
                return String(bytes, Charset.forName("UTF-16BE"))
            }
        }

        strictDecode(bytes, StandardCharsets.UTF_8)?.let { text ->
            if (!text.contains('\u0000') && !hasControlGarbage(text)) return text
        }

        var best: String? = null
        var bestScore = Int.MIN_VALUE
        for (name in CANDIDATES) {
            val text = strictDecode(bytes, Charset.forName(name)) ?: continue
            val value = score(text, name)
            if (value > bestScore) {
                bestScore = value
                best = text
            }
        }
        return best ?: String(bytes, Charset.forName("GB18030"))
    }

    private val CANDIDATES = listOf("GB18030", "Shift_JIS", "Big5")

    private fun strictDecode(bytes: ByteArray, charset: Charset): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun hasControlGarbage(text: String): Boolean =
        text.any { it.code in 0x01..0x08 || it.code in 0x0E..0x1F || it.code in 0x80..0x9F }

    private fun score(text: String, charsetName: String): Int {
        var score = 0
        for (ch in text) {
            when {
                ch == '\uFFFD' -> score -= 100
                ch in '\u3040'..'\u30FF' -> score += 6 // kana => Japanese
                ch in '\u4E00'..'\u9FFF' -> score += 2
                ch in '\uAC00'..'\uD7AF' -> score += 2
                ch.code in 0x00..0x08 || ch.code in 0x0E..0x1F -> score -= 40
                ch.code in 0x80..0x9F -> score -= 20
            }
        }
        if (charsetName == "Shift_JIS" && score > 0) score += 1
        for (ch in SIMPLIFIED_HINTS) if (text.contains(ch)) score += 1
        for (ch in TRADITIONAL_HINTS) if (text.contains(ch)) score += 1
        return score
    }

    private val SIMPLIFIED_HINTS = "这说国时来后里们个为会对开关门见"
    private val TRADITIONAL_HINTS = "這說國時來後裡們個為會對開關門見"
}
