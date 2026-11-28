package com.subflow.app.data

import android.content.Context

enum class SubtitlePosition {
    TOP,
    BOTTOM,
}

data class SubtitleStyle(
    val textAlpha: Float = 0.95f,
    val backgroundAlpha: Float = 0.35f,
    val fontSizeSp: Float = 20f,
    val offsetMs: Long = 0L,
    val position: SubtitlePosition = SubtitlePosition.BOTTOM,
    val displayMode: SubtitleDisplayMode = SubtitleDisplayMode.TRANSLATION,
)

class PlayerPreferences(context: Context) {

    private val preferences = context.getSharedPreferences("subflow_player", Context.MODE_PRIVATE)

    fun load(): SubtitleStyle {
        return SubtitleStyle(
            textAlpha = preferences.getFloat("text_alpha", 0.95f),
            backgroundAlpha = preferences.getFloat("background_alpha", 0.35f),
            fontSizeSp = preferences.getFloat("font_size", 20f),
            offsetMs = preferences.getLong("offset_ms", 0L),
            position = runCatching {
                SubtitlePosition.valueOf(preferences.getString("position", "BOTTOM") ?: "BOTTOM")
            }.getOrDefault(SubtitlePosition.BOTTOM),
            displayMode = runCatching {
                SubtitleDisplayMode.valueOf(preferences.getString("display_mode", "TRANSLATION") ?: "TRANSLATION")
            }.getOrDefault(SubtitleDisplayMode.TRANSLATION),
        )
    }

    fun save(style: SubtitleStyle) {
        preferences.edit()
            .putFloat("text_alpha", style.textAlpha)
            .putFloat("background_alpha", style.backgroundAlpha)
            .putFloat("font_size", style.fontSizeSp)
            .putLong("offset_ms", style.offsetMs)
            .putString("position", style.position.name)
            .putString("display_mode", style.displayMode.name)
            .apply()
    }
}
