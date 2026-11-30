package com.subflow.app.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

/**
 * SF-403 configuration of the system overlay ("floating subtitles").
 *
 * Position is stored as a fraction of the screen instead of raw pixels so that
 * it survives rotation, resolution changes and the overlay being dragged on a
 * different display size.
 */
data class OverlayConfig(
    val projectUri: String = "",
    val projectName: String = "",
    val displayMode: SubtitleDisplayMode = SubtitleDisplayMode.TRANSLATION,
    val fontSizeSp: Float = 20f,
    val textAlpha: Float = 0.95f,
    val backgroundAlpha: Float = 0.35f,
    val widthFraction: Float = 0.92f,
    val xFraction: Float = 0.04f,
    val yFraction: Float = 0.78f,
    /** Positive shows a cue later than the clock; kept for SF-404 calibration. */
    val delayMs: Long = 0L,
) {
    fun normalized(): OverlayConfig = copy(
        fontSizeSp = fontSizeSp.coerceIn(12f, 40f),
        textAlpha = textAlpha.coerceIn(0.2f, 1f),
        backgroundAlpha = backgroundAlpha.coerceIn(0f, 0.9f),
        widthFraction = widthFraction.coerceIn(0.4f, 1f),
        xFraction = xFraction.coerceIn(0f, 1f),
        yFraction = yFraction.coerceIn(0f, 1f),
        delayMs = delayMs.coerceIn(-30_000L, 30_000L),
    )

    fun encode(): String {
        val safe = normalized()
        return JSONObject()
            .put("version", 1)
            .put("projectUri", safe.projectUri)
            .put("projectName", safe.projectName)
            .put("displayMode", safe.displayMode.name)
            .put("fontSizeSp", safe.fontSizeSp.toDouble())
            .put("textAlpha", safe.textAlpha.toDouble())
            .put("backgroundAlpha", safe.backgroundAlpha.toDouble())
            .put("widthFraction", safe.widthFraction.toDouble())
            .put("xFraction", safe.xFraction.toDouble())
            .put("yFraction", safe.yFraction.toDouble())
            .put("delayMs", safe.delayMs)
            .toString()
    }

    companion object {
        fun decode(raw: String?): OverlayConfig {
            if (raw.isNullOrBlank()) return OverlayConfig()
            return runCatching {
                val root = JSONObject(raw)
                OverlayConfig(
                    projectUri = root.optString("projectUri", ""),
                    projectName = root.optString("projectName", ""),
                    displayMode = runCatching {
                        SubtitleDisplayMode.valueOf(
                            root.optString("displayMode", SubtitleDisplayMode.TRANSLATION.name),
                        )
                    }.getOrDefault(SubtitleDisplayMode.TRANSLATION),
                    fontSizeSp = root.optDouble("fontSizeSp", 20.0).toFloat(),
                    textAlpha = root.optDouble("textAlpha", 0.95).toFloat(),
                    backgroundAlpha = root.optDouble("backgroundAlpha", 0.35).toFloat(),
                    widthFraction = root.optDouble("widthFraction", 0.92).toFloat(),
                    xFraction = root.optDouble("xFraction", 0.04).toFloat(),
                    yFraction = root.optDouble("yFraction", 0.78).toFloat(),
                    delayMs = root.optLong("delayMs", 0L),
                ).normalized()
            }.getOrDefault(OverlayConfig())
        }
    }
}

class OverlayPreferences(context: Context) {

    private val preferences = context.getSharedPreferences("subflow_overlay", Context.MODE_PRIVATE)

    fun load(): OverlayConfig = OverlayConfig.decode(preferences.getString(KEY, null))

    fun save(config: OverlayConfig) {
        preferences.edit { putString(KEY, config.normalized().encode()) }
    }

    private companion object {
        const val KEY = "overlay_config"
    }
}
