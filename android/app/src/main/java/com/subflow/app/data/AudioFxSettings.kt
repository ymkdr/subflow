package com.subflow.app.data

import android.content.Context

/**
 * B39 audio tweaks: preferred audio track language, volume boost and a plain
 * audio delay. The processors are attached when the playback service builds its
 * audio sink, so changes take effect the next time a video is opened.
 */
class AudioFxSettings(context: Context) {

    private val prefs = context.getSharedPreferences("subflow_player", Context.MODE_PRIVATE)

    /** "auto", "zh", "ja", "en"; auto keeps the first track. */
    var preferredAudioLanguage: String
        get() = prefs.getString(KEY_LANG, LANG_AUTO) ?: LANG_AUTO
        set(value) = prefs.edit().putString(KEY_LANG, value).apply()

    /** Extra gain in dB, 0 means untouched. */
    var boostDb: Int
        get() = prefs.getInt(KEY_BOOST_DB, 0)
        set(value) = prefs.edit().putInt(KEY_BOOST_DB, value).apply()

    /** Positive shifts sound later, negative earlier; in milliseconds. */
    var delayMs: Int
        get() = prefs.getInt(KEY_DELAY_MS, 0)
        set(value) = prefs.edit().putInt(KEY_DELAY_MS, value).apply()

    companion object {
        const val LANG_AUTO = "auto"
        const val LANG_ZH = "zh"
        const val LANG_JA = "ja"
        const val LANG_EN = "en"
        private const val KEY_LANG = "preferred_audio_language"
        private const val KEY_BOOST_DB = "audio_boost_db"
        private const val KEY_DELAY_MS = "audio_delay_ms"
    }
}
