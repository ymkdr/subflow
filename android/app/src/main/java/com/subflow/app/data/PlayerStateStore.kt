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

    /** Last playback position in ms, used for resume. */
    fun position(uri: String): Long = prefs.getLong("position_$uri", 0L)

    fun setPosition(uri: String, value: Long) {
        prefs.edit().putLong("position_$uri", value).apply()
    }

    /** Keep audio playing when the app leaves the foreground. */
    var backgroundPlayback: Boolean
        get() = prefs.getBoolean("background_playback", false)
        set(value) = prefs.edit().putBoolean("background_playback", value).apply()

    /** SAF tree that may contain sidecar .srt/.ass files. */
    var sidecarTreeUri: String
        get() = prefs.getString("sidecar_tree", "").orEmpty()
        set(value) = prefs.edit().putString("sidecar_tree", value).apply()

    /** 0 = pause, 1 = play next, 2 = loop this item. */
    var endAction: Int
        get() = prefs.getInt("end_action", 0)
        set(value) = prefs.edit().putInt("end_action", value).apply()

    /** Ask for POST_NOTIFICATIONS only once; repeated dialogs feel broken. */
    var notificationPermissionAsked: Boolean
        get() = prefs.getBoolean("notification_permission_asked", false)
        set(value) = prefs.edit().putBoolean("notification_permission_asked", value).apply()

    fun setSubtitleDelayMs(uri: String, value: Int) {
        prefs.edit().putInt("delay_$uri", value).apply()
    }
}