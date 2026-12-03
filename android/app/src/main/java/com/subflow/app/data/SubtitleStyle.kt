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
    /** Free drag offset as a fraction of screen size, roughly -0.35..0.35. */
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    /** Pinch zoom of the subtitle box, 0.7..2.0. */
    val scale: Float = 1f,
) {
    /**
     * Keeps a saved style inside the range that is still visible. The bottom
     * anchor already sits 190dp above the edge, so dragging further down used
     * to push the subtitle off-screen and persist that — invisible forever.
     */
    fun sanitized(): SubtitleStyle {
        val minY = if (position == SubtitlePosition.TOP) -0.10f else -0.28f
        val maxY = if (position == SubtitlePosition.TOP) 0.28f else 0.18f
        return copy(
            textAlpha = textAlpha.coerceIn(0.2f, 1f),
            backgroundAlpha = backgroundAlpha.coerceIn(0f, 0.9f),
            fontSizeSp = fontSizeSp.coerceIn(14f, 36f),
            offsetX = offsetX.coerceIn(-0.35f, 0.35f),
            offsetY = offsetY.coerceIn(minY, maxY),
            scale = scale.coerceIn(0.7f, 2f),
        )
    }
}

class PlayerPreferences(context: Context) {

    private val preferences = context.getSharedPreferences("subflow_player", Context.MODE_PRIVATE)

    fun load(uri: String? = null): SubtitleStyle {
        val base = loadGlobal()
        if (uri.isNullOrBlank()) return base
        val p = videoPrefix(uri)
        if (!preferences.getBoolean(p + "set", false)) return base
        return base.copy(
            textAlpha = preferences.getFloat(p + "text_alpha", base.textAlpha),
            backgroundAlpha = preferences.getFloat(p + "background_alpha", base.backgroundAlpha),
            fontSizeSp = preferences.getFloat(p + "font_size", base.fontSizeSp),
            position = runCatching {
                SubtitlePosition.valueOf(
                    preferences.getString(p + "position", base.position.name) ?: base.position.name,
                )
            }.getOrDefault(base.position),
            displayMode = runCatching {
                SubtitleDisplayMode.valueOf(
                    preferences.getString(p + "display_mode", base.displayMode.name)
                        ?: base.displayMode.name,
                )
            }.getOrDefault(base.displayMode),
            offsetX = preferences.getFloat(p + "offset_x", base.offsetX),
            offsetY = preferences.getFloat(p + "offset_y", base.offsetY),
            scale = preferences.getFloat(p + "scale", base.scale),
        ).sanitized()
    }

    private fun loadGlobal(): SubtitleStyle {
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
            offsetX = preferences.getFloat("subtitle_offset_x", 0f),
            offsetY = preferences.getFloat("subtitle_offset_y", 0f),
            scale = preferences.getFloat("subtitle_scale", 1f),
        ).sanitized()
    }

    fun save(style: SubtitleStyle, uri: String? = null) {
        val editor = preferences.edit()
            .putFloat("text_alpha", style.textAlpha)
            .putFloat("background_alpha", style.backgroundAlpha)
            .putFloat("font_size", style.fontSizeSp)
            .putLong("offset_ms", style.offsetMs)
            .putString("position", style.position.name)
            .putString("display_mode", style.displayMode.name)
            .putFloat("subtitle_offset_x", style.offsetX)
            .putFloat("subtitle_offset_y", style.offsetY)
            .putFloat("subtitle_scale", style.scale)
        if (!uri.isNullOrBlank()) {
            val p = videoPrefix(uri)
            editor
                .putBoolean(p + "set", true)
                .putFloat(p + "text_alpha", style.textAlpha)
                .putFloat(p + "background_alpha", style.backgroundAlpha)
                .putFloat(p + "font_size", style.fontSizeSp)
                .putString(p + "position", style.position.name)
                .putString(p + "display_mode", style.displayMode.name)
                .putFloat(p + "offset_x", style.offsetX)
                .putFloat(p + "offset_y", style.offsetY)
                .putFloat(p + "scale", style.scale)
        }
        editor.apply()
    }

    private fun videoPrefix(uri: String): String = "v_" + uri.hashCode() + "_"
}
