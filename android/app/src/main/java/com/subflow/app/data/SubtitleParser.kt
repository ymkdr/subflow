package com.subflow.app.data

/**
 * Tolerant subtitle parser for SRT, WebVTT, ASS/SSA.
 *
 * SRT: BOM handled by SubtitleRepository/decoder, CRLF, comma or dot
 * milliseconds, 1-3 digit fractions, multi-line cues and common HTML/ASS tags.
 * VTT: WEBVTT header, optional cue ids, cue settings on the timing line,
 * MM:SS.mmm timestamps and HTML entities.
 * ASS/SSA: [Events] Dialogue lines, Format-driven column order, \N / \n / \h
 * and override blocks. Invalid blocks are skipped.
 */
object SubtitleParser {

    // Hours are optional so WebVTT's MM:SS.mmm also matches. Groups:
    // start 1=HH:,2=MM,3=SS,4=fff; end 5=HH:,6=MM,7=SS,8=fff.
    private val timeLine = Regex(
        """(\d{1,3}:)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})\s*-->\s*(\d{1,3}:)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})""",
    )
    private val htmlTag = Regex("""<[^>]+>""")
    private val assTag = Regex("""\{\\[^}]*\}""")
    private val assTime = Regex("""(\d{1,3}):(\d{1,2}):(\d{1,2})[.,](\d{1,2})""")
    private val defaultAssFormat = listOf(
        "layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text",
    )

    fun parse(raw: String): List<SubtitleCue> {
        val normalized = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (normalized.isEmpty()) return emptyList()

        return when {
            normalized.startsWith("WEBVTT", ignoreCase = true) -> parseTimedBlocks(
                stripVttHeader(normalized),
                decodeEntities = true,
            )
            isAss(normalized) -> parseAss(normalized)
            else -> parseTimedBlocks(normalized, decodeEntities = true)
        }
    }

    private fun isAss(raw: String): Boolean {
        val lower = raw.lowercase()
        return lower.contains("[script info]") ||
            lower.contains("\n[events]") ||
            (lower.contains("\ndialogue:") && lower.contains("\nformat:"))
    }

    private fun stripVttHeader(raw: String): String {
        val end = raw.indexOf("\n\n")
        return if (end < 0) "" else raw.substring(end + 2)
    }

    private fun parseTimedBlocks(raw: String, decodeEntities: Boolean): List<SubtitleCue> {
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<SubtitleCue>()
        // Blank lines separate cues; some VTT/SRT files use several.
        for (block in raw.split(Regex("""\n\s*\n"""))) {
            val lines = block.lines()
            val timeIndex = lines.indexOfFirst { timeLine.containsMatchIn(it) }
            if (timeIndex < 0) continue

            val match = timeLine.find(lines[timeIndex]) ?: continue
            val startMs = toMillis(match, 1)
            val endMs = toMillis(match, 5)
            if (endMs <= startMs) continue

            // Strip markup before decoding entities, otherwise a literal
            // "&lt;line&gt;" would be mistaken for a tag and deleted.
            var text = lines.drop(timeIndex + 1).joinToString("\n")
                .replace(htmlTag, "")
                .replace(assTag, "")
            if (decodeEntities) text = decodeEntities(text)
            text = text.trim()
            if (text.isEmpty()) continue

            result += SubtitleCue(startMs = startMs, endMs = endMs, text = text)
        }
        return result.sortedBy { it.startMs }
    }

    /** offset points at the optional "HH:" group; minutes/seconds/fraction follow. */
    private fun toMillis(match: MatchResult, offset: Int): Long {
        val values = match.groupValues
        val hours = values[offset].removeSuffix(":").toLongOrNull() ?: 0L
        val minutes = values[offset + 1].toLongOrNull() ?: 0L
        val seconds = values[offset + 2].toLongOrNull() ?: 0L
        val fraction = values[offset + 3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + fraction
    }

    private fun parseAss(raw: String): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        var inEvents = false
        var format = defaultAssFormat
        for (line in raw.lines()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("[")) {
                inEvents = trimmed.equals("[Events]", ignoreCase = true)
                continue
            }
            if (!inEvents || trimmed.isEmpty()) continue
            if (trimmed.startsWith("Format:", ignoreCase = true)) {
                format = trimmed.substringAfter(':').split(',').map { it.trim().lowercase() }
                continue
            }
            if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) continue

            val parts = trimmed.substringAfter(':').split(',', limit = format.size)
            if (parts.size < format.size) continue
            val startIndex = format.indexOf("start")
            val endIndex = format.indexOf("end")
            val textIndex = format.indexOf("text")
            if (startIndex < 0 || endIndex < 0 || textIndex < 0) continue

            val startMs = assTimeToMillis(parts[startIndex]) ?: continue
            val endMs = assTimeToMillis(parts[endIndex]) ?: continue
            if (endMs <= startMs) continue

            val text = cleanAssText(parts[textIndex])
            if (text.isEmpty()) continue
            result += SubtitleCue(startMs = startMs, endMs = endMs, text = text)
        }
        return result.sortedBy { it.startMs }
    }

    private fun assTimeToMillis(value: String): Long? {
        val match = assTime.find(value.trim()) ?: return null
        val groups = match.groupValues
        val hours = groups[1].toLongOrNull() ?: 0L
        val minutes = groups[2].toLongOrNull() ?: 0L
        val seconds = groups[3].toLongOrNull() ?: 0L
        // ASS uses centiseconds: .5 means 50 cs, so pad instead of left-align.
        val centis = groups[4].padEnd(2, '0').take(2).toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + centis * 10
    }

    private fun cleanAssText(raw: String): String {
        var text = raw
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")
            .replace(assTag, "")
            .replace(htmlTag, "")
        text = decodeEntities(text)
        return text.lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    private fun decodeEntities(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    /**
     * Returns the cue covering [positionMs], or null.
     * When cues overlap, the one with the latest start wins.
     */
    fun findCue(cues: List<SubtitleCue>, positionMs: Long): SubtitleCue? {
        if (cues.isEmpty()) return null
        var low = 0
        var high = cues.size - 1
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return null
        val cue = cues[candidate]
        return cue.takeIf { positionMs < it.endMs }
    }
}
