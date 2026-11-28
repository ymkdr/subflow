package com.subflow.app.data

enum class SubtitleDisplayMode {
    SOURCE,
    TRANSLATION,
    BILINGUAL,
}

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translation: String? = null,
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)

    fun displayText(mode: SubtitleDisplayMode): String {
        return when (mode) {
            SubtitleDisplayMode.SOURCE -> text
            SubtitleDisplayMode.TRANSLATION -> translation?.takeIf { it.isNotBlank() } ?: text
            SubtitleDisplayMode.BILINGUAL -> {
                val translated = translation?.takeIf { it.isNotBlank() }
                if (translated == null) text else text + "\n" + translated
            }
        }
    }
}
