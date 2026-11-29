package com.subflow.app.data

import kotlin.math.max
import kotlin.math.min

/**
 * Turns ASR segments into subtitle cues. The timing is anchored to the VAD
 * segment; long segments are split by punctuation and character share.
 */
object AsrCueBuilder {

    private val softBreak = setOf('，', ',', '、', '：', ':', '—', '–')

    fun build(
        segments: List<AsrSegment>,
        maxWidth: Int = 36,
        maxDurationMs: Long = 10_000,
        minDurationMs: Long = 900,
    ): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        for (segment in segments) {
            val duration = (segment.endMs - segment.startMs).coerceAtLeast(300)
            val chunks = capDuration(
                splitText(segment.text, maxWidth),
                duration,
                maxDurationMs,
            ).map { punctuate(it) }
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
                // A very short text chunk can still inherit a long VAD tail;
                // cap the visible cue instead of leaving it on screen.
                if (maxDurationMs > 0) end = min(end, cursor + maxDurationMs)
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

    /**
     * Text width alone does not bound cue duration: a short 9 s segment with
     * few words stayed on screen for 9 s. Split the longest text chunk at a
     * word/character boundary until there are enough pieces for [maxDurationMs].
     */
    private fun capDuration(
        chunks: List<String>,
        durationMs: Long,
        maxDurationMs: Long,
    ): List<String> {
        if (maxDurationMs <= 0 || durationMs <= maxDurationMs || chunks.isEmpty()) return chunks
        val wanted = ((durationMs + maxDurationMs - 1) / maxDurationMs).toInt().coerceAtLeast(2)
        val pieces = chunks.toMutableList()
        while (pieces.size < wanted) {
            val index = pieces.indices.maxByOrNull { pieces[it].length } ?: break
            val split = splitInHalf(pieces[index]) ?: break
            pieces[index] = split.first
            pieces.add(index + 1, split.second)
        }
        return pieces
    }

    /** Splits at the space nearest the middle; CJK has no space, so use the middle. */
    private fun splitInHalf(text: String): Pair<String, String>? {
        val trimmed = text.trim()
        if (trimmed.length < 6) return null
        val middle = trimmed.length / 2
        val left = trimmed.lastIndexOf(' ', middle)
        val right = trimmed.indexOf(' ', middle)
        val cut = when {
            left > 0 && (right < 0 || middle - left <= right - middle) -> left
            right > 0 -> right
            else -> middle
        }
        val first = trimmed.substring(0, cut).trim()
        val second = trimmed.substring(cut).trim()
        if (first.isBlank() || second.isBlank()) return null
        return first to second
    }

    private fun splitText(text: String, maxWidth: Int): List<String> {
        val normalized = text.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()

        val sentences = mutableListOf<String>()
        val current = StringBuilder()
        for ((index, char) in normalized.withIndex()) {
            current.append(char)
            if (PunctuationRules.isSentenceEnd(normalized, index)) {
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
        if (last in "。！？!?；;….") return trimmed
        if (last.isCjk()) return trimmed + "。"
        // English subtitles should close like a sentence too. This is applied
        // after splitting, so it cannot create a false sentence boundary.
        return if (last.isLetterOrDigit()) trimmed + "." else trimmed
    }

    private fun displayWidth(text: String): Int = text.sumOf { if (isCjk(it)) 2 else 1 }

    private fun isCjk(char: Char): Boolean {
        return char in '\u3400'..'\u4dbf' ||
            char in '\u4e00'..'\u9fff' ||
            char in '\u3040'..'\u30ff' ||
            char in '\uac00'..'\ud7af'
    }
}
