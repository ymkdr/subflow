package com.subflow.app.data

import android.content.Context

/**
 * B36: which decoder the player should prefer.
 *
 * The choice is applied when the playback service builds its renderers, so it
 * takes effect the next time a video is opened (restarting playback mid-file
 * would drop the buffer and the position).
 */
class DecoderSettings(context: Context) {

    private val prefs = context.getSharedPreferences("subflow_player", Context.MODE_PRIVATE)

    var forceSoftware: Boolean
        get() = prefs.getBoolean(KEY_FORCE_SOFTWARE, false)
        set(value) = prefs.edit().putBoolean(KEY_FORCE_SOFTWARE, value).apply()

    private companion object {
        const val KEY_FORCE_SOFTWARE = "force_software_decoder"
    }
}
