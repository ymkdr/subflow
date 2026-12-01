package com.subflow.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * SF-B58 custom backdrop: a user image (static or animated) behind the app.
 *
 * [dark] is the measured tone of the image; the theme uses it to pick light or
 * dark text and the scrim strength, so text stays readable on any picture.
 */
data class BackdropState(
    val uri: String? = null,
    val blur: Float = 10f,
    val dark: Boolean = true,
) {
    val active: Boolean get() = uri != null
}

object BackdropHub {
    val state = MutableStateFlow(BackdropState())
}

class BackdropSettings(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_backdrop", Context.MODE_PRIVATE)

    fun state(): BackdropState = BackdropState(
        uri = prefs.getString(KEY_URI, null),
        blur = prefs.getFloat(KEY_BLUR, 10f),
        dark = prefs.getBoolean(KEY_DARK, true),
    )

    fun update(state: BackdropState) {
        prefs.edit()
            .putString(KEY_URI, state.uri)
            .putFloat(KEY_BLUR, state.blur)
            .putBoolean(KEY_DARK, state.dark)
            .apply()
        BackdropHub.state.value = state
    }

    fun clear() = update(BackdropState())

    private companion object {
        const val KEY_URI = "uri"
        const val KEY_BLUR = "blur"
        const val KEY_DARK = "dark"
    }
}

/** Average luminance of the first frame; decides the text tone. */
object ImageTone {
    fun isDark(context: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return true
        val smallest = minOf(bounds.outWidth, bounds.outHeight)
        val sample = Integer.highestOneBit(maxOf(1, smallest / 48)).coerceAtLeast(1)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return true
        var sum = 0.0
        var count = 0
        val stepX = maxOf(1, bitmap.width / 12)
        val stepY = maxOf(1, bitmap.height / 12)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val lum = 0.2126 * ((pixel shr 16) and 0xFF) +
                    0.7152 * ((pixel shr 8) and 0xFF) +
                    0.0722 * (pixel and 0xFF)
                sum += lum
                count++
                x += stepX
            }
            y += stepY
        }
        bitmap.recycle()
        count > 0 && (sum / count) < 140.0
    }.getOrDefault(true)
}
