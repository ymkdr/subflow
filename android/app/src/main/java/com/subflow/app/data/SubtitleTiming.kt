package com.subflow.app.data

/**
 * Pure time/merge operations behind the SF-302 editor.
 *
 * Kept away from Compose so the clamping rules can be unit-tested. Every
 * operation preserves cue order and never produces a negative or sub-300 ms
 * cue.
 */
object SubtitleTiming {

    const val MIN_DURATION_MS = 300L

    /** Moves every cue. If the shift would go before 0, clamp to the file start. */
    fun shiftAll(cues: List<SubtitleCue>, deltaMs: Long): List<SubtitleCue> {
        if (cues.isEmpty() || deltaMs == 0L) return cues
        val first = cues.minOf { it.startMs }
        val effective = if (deltaMs < 0) maxOf(deltaMs, -first) else deltaMs
        if (effective == 0L) return cues
        return cues.map {
            it.copy(
                startMs = (it.startMs + effective).coerceAtLeast(0L),
                endMs = (it.endMs + effective).coerceAtLeast(0L),
            )
        }
    }

    fun shiftStart(cue: SubtitleCue, deltaMs: Long): SubtitleCue {
        val upper = maxOf(0L, cue.endMs - MIN_DURATION_MS)
        val start = (cue.startMs + deltaMs).coerceIn(0L, upper)
        return cue.copy(startMs = start)
    }

    fun shiftEnd(cue: SubtitleCue, deltaMs: Long): SubtitleCue {
        val end = (cue.endMs + deltaMs).coerceAtLeast(cue.startMs + MIN_DURATION_MS)
        return cue.copy(endMs = end)
    }

    fun startAt(cue: SubtitleCue, positionMs: Long): SubtitleCue {
        if (positionMs < 0 || positionMs > cue.endMs - MIN_DURATION_MS) return cue
        return cue.copy(startMs = positionMs)
    }

    fun endAt(cue: SubtitleCue, positionMs: Long): SubtitleCue {
        if (positionMs < cue.startMs + MIN_DURATION_MS) return cue
        return cue.copy(endMs = positionMs)
    }

    /**
     * Splits one cue at a playhead position. Text is divided near the same
     * time proportion; Latin text prefers a nearby space, CJK uses a character
     * boundary. Returns null when the split would create a sub-300 ms cue or
     * text too short to divide.
     */
    fun splitAt(cue: SubtitleCue, atMs: Long): Pair<SubtitleCue, SubtitleCue>? {
        if (atMs <= cue.startMs + MIN_DURATION_MS) return null
        if (atMs >= cue.endMs - MIN_DURATION_MS) return null
        if (cue.text.trim().length < 4) return null
        val fraction = (atMs - cue.startMs).toDouble() / (cue.endMs - cue.startMs)
        val source = splitText(cue.text, fraction) ?: return null
        val existingTranslation = cue.translation
        val translated = if (existingTranslation != null) {
            splitText(existingTranslation, fraction) ?: return null
        } else {
            null
        }
        return cue.copy(
            endMs = atMs,
            text = source.first,
            translation = translated?.first,
        ) to cue.copy(
            startMs = atMs,
            text = source.second,
            translation = translated?.second,
        )
    }

    private fun splitText(text: String, fraction: Double): Pair<String, String>? {
        val trimmed = text.trim()
        if (trimmed.length < 4) return null
        val target = (trimmed.length * fraction).toInt().coerceIn(1, trimmed.length - 1)
        var cut = target
        // Prefer a space for Latin text; never split inside a word if avoidable.
        if (trimmed[target].isLetterOrDigit() && trimmed[target - 1].isLetterOrDigit()) {
            val left = trimmed.lastIndexOf(' ', target)
            val right = trimmed.indexOf(' ', target)
            if (left > 0 || right > 0) {
                cut = when {
                    left > 0 && (right < 0 || target - left <= right - target) -> left
                    right > 0 -> right
                    else -> target
                }
            }
        }
        val first = trimmed.substring(0, cut).trim()
        val second = trimmed.substring(cut).trim()
        if (first.isEmpty() || second.isEmpty()) return null
        return first to second
    }

    /** Joins the selected cue with the next one; used after an over-split cue. */
    fun mergeWithNext(cue: SubtitleCue, next: SubtitleCue): SubtitleCue = cue.copy(
        endMs = maxOf(cue.endMs, next.endMs),
        text = join(cue.text, next.text),
        translation = joinNullable(cue.translation, next.translation),
    )

    private fun join(left: String, right: String): String {
        if (left.isBlank()) return right
        if (right.isBlank()) return left
        val glue = !left.last().isCjk() && !right.first().isCjk()
        return if (glue) left + " " + right else left + right
    }

    private fun joinNullable(left: String?, right: String?): String? {
        val a = left?.takeIf { it.isNotBlank() }
        val b = right?.takeIf { it.isNotBlank() }
        return when {
            a == null -> b
            b == null -> a
            else -> join(a, b)
        }
    }
}
