package com.subflow.app.data

/**
 * A deliberately tolerant SRT parser.
 *
 * Supports BOM, CRLF, comma or dot milliseconds, 1-3 digit fractions,
 * multi-line cues and common HTML/ASS tags. Invalid blocks are skipped.
 */
object SubtitleParser {

    private val timeLine = Regex(
        """(\d{1,3}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,3}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val htmlTag = Regex("""<[^>]+>""")
    private val assTag = Regex("""\{\\[^}]*\}""")

    fun parse(raw: String): List<SubtitleCue> {
        val normalized = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()

        if (normalized.isEmpty()) return emptyList()

        val result = mutableListOf<SubtitleCue>()
        val blocks = normalized.split(Regex("""\n\s*\n"""))

        for (block in blocks) {
            val lines = block.lines()
            val timeIndex = lines.indexOfFirst { timeLine.containsMatchIn(it) }
            if (timeIndex < 0) continue

            val match = timeLine.find(lines[timeIndex]) ?: continue
            val startMs = toMillis(match.groupValues, 1)
            val endMs = toMillis(match.groupValues, 5)
            if (endMs <= startMs) continue

            val text = lines
                .drop(timeIndex + 1)
                .joinToString("\n")
                .replace(htmlTag, "")
                .replace(assTag, "")
                .trim()
            if (text.isEmpty()) continue

            result += SubtitleCue(startMs = startMs, endMs = endMs, text = text)
        }

        return result.sortedBy { it.startMs }
    }

    private fun toMillis(groups: List<String>, offset: Int): Long {
        val hours = groups[offset].toLongOrNull() ?: 0L
        val minutes = groups[offset + 1].toLongOrNull() ?: 0L
        val seconds = groups[offset + 2].toLongOrNull() ?: 0L
        val fraction = groups[offset + 3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((hours * 60 + minutes) * 60 + seconds) * 1000 + fraction
    }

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
