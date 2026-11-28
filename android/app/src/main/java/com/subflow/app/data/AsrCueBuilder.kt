package com.subflow.app.data

import kotlin.math.max
import kotlin.math.min

/**
 * Turns ASR segments into subtitle cues. The timing is anchored to the VAD
 * segment; long segments are split by punctuation and character share.
 */
object AsrCueBuilder {

    private val sentenceEnd = setOf('。', '！', '？', '!', '?', '；', ';', '…')
    private val softBreak = setOf('，', ',', '、', '：', ':', '—', '–')

    fun build(
        segments: List<AsrSegment>,
        maxWidth: Int = 36,
        maxDurationMs: Long = 7_000,
        minDurationMs: Long = 900,
    ): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (segment in segments) {
            val duration = (segment.endMs - segment.startMs).coerceAtLeast(300)
            val chunks = splitText(segment.text, maxWidth)
            if (chunks.isEmpty()) continue

            val totalWidth = chunks.sumOf { displayWidth(it) }.coerceAtLeast(1)
            var cursor = segment.startMs
            for ((index, chunk) in chunks.withIndex()) {
                val share = displayWidth(chunk).toDouble() / totalWidth
                var end = if (index == chunks.lastIndex) {
                    segment.endMs
                } else {
                    cursor + (duration * share).toLong()
                }
                end = min(end, segment.endMs)
                if (end - cursor < minDurationMs) {
                    end = min(segment.endMs, cursor + minDurationMs)
                }
                if (end > cursor) {
                    cues += SubtitleCue(cursor, end, chunk)
                }
                cursor = end
            }
        }
        // ASR sometimes emits only punctuation for music/noise ("。" or "？").
        // Those used to show up as a lonely full stop before anyone spoke.
        return cues.filter { cue -> cue.text.any { it.isLetterOrDigit() } }
    }

    private fun splitText(text: String, maxWidth: Int): List<String> {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()

        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        for (char in normalized) {
            current.append(char)
            if (char in sentenceEnd) {
                sentences += current.toString().trim()
                current.clear()
            }
        }
        if (current.isNotBlank()) sentences += current.toString().trim()

        val chunks = mutableListOf<String>()
        // A cue may be two visual lines. Only hard-split when a sentence
        // exceeds roughly two lines; otherwise let the overlay wrap it.
        val twoLines = maxWidth * 2
        for (sentence in sentences) {
            if (displayWidth(sentence) <= twoLines) {
                chunks += sentence
                continue
            }
            var rest = sentence
            while (displayWidth(rest) > twoLines) {
                var width = 0
                var cut = 0
                var lastSoft = 0
                for ((index, char) in rest.withIndex()) {
                    val w = if (isCjk(char)) 2 else 1
                    if (width + w > twoLines) break
                    width += w
                    cut = index + 1
                    if (char in softBreak || char == ' ') lastSoft = index + 1
                }
                if (lastSoft >= max(4, twoLines / 3)) cut = lastSoft
                if (cut <= 0) cut = 1
                chunks += rest.substring(0, cut).trim()
                rest = rest.substring(cut).trim()
            }
            if (rest.isNotEmpty()) chunks += rest
        }
        return chunks.map { punctuate(it) }
    }

    /**
     * Chinese needs a closing full stop; English/Japanese-latin text must not
     * get one, otherwise a cue ends with "system.。" or "hello。" and reads as a
     * typo in every English video.
     */
    private fun punctuate(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        val last = trimmed.last()
        if (last in "。！？!?；;…") return trimmed
        return if (last.isCjk()) trimmed + "。" else trimmed
    }

    private fun displayWidth(text: String): Int = text.sumOf { if (isCjk(it)) 2 else 1 }

    private fun isCjk(char: Char): Boolean {
        return char in '\u3400'..'\u4dbf' ||
            char in '\u4e00'..'\u9fff' ||
            char in '\u3040'..'\u30ff' ||
            char in '\uac00'..'\ud7af'
    }
}
