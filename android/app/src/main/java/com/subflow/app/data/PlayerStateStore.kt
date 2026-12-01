package com.subflow.app.data

import android.content.Context

/** Per-video playback state (speed and fine subtitle delay). */
class PlayerStateStore(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_player_state", Context.MODE_PRIVATE)

    fun speed(uri: String): Float = prefs.getFloat("speed_$uri", 1f)

    fun setSpeed(uri: String, value: Float) {
        prefs.edit().putFloat("speed_$uri", value).apply()
    }

    fun subtitleDelayMs(uri: String): Int = prefs.getInt("delay_$uri", 0)

    /** Keep audio playing when the app leaves the foreground. */
    var backgroundPlayback: Boolean
        get() = prefs.getBoolean("background_playback", false)
        set(value) = prefs.edit().putBoolean("background_playback", value).apply()

    fun setSubtitleDelayMs(uri: String, value: Int) {
        prefs.edit().putInt("delay_$uri", value).apply()
    }
}