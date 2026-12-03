package com.subflow.app.data

import android.content.Context

/**
 * Which provider to use, and how.
 *
 * Base URL and model are stored so the user does not retype them; the API key
 * stays in memory unless the user explicitly opts into saving it on the device
 * (ADR-004: no key leaves the phone, and by default it is not even written).
 */
class TranslationSettings(context: Context) {

    private val prefs = context.getSharedPreferences("subflow_translation", Context.MODE_PRIVATE)

    var presetId: String
        get() = prefs.getString(KEY_PRESET, TranslationPresets.default.id) ?: TranslationPresets.default.id
        set(value) = prefs.edit().putString(KEY_PRESET, value).apply()

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_BASE_URL, value).apply()

    var model: String
        get() = prefs.getString(KEY_MODEL, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_MODEL, value).apply()

    var saveKeyOnDevice: Boolean
        get() = prefs.getBoolean(KEY_SAVE_KEY, false)
        set(value) = prefs.edit().putBoolean(KEY_SAVE_KEY, value).apply()

    /** Generate subtitles in the target language, or keep the source only. */
    var generateTranslate: Boolean
        get() = prefs.getBoolean(KEY_GENERATE_TRANSLATE, true)
        set(value) = prefs.edit().putBoolean(KEY_GENERATE_TRANSLATE, value).apply()

    /**
     * B56 "hybrid": offline by default (on-device models, no key), or the
     * configured API model when quality matters more.
     */
    var engine: String
        get() = prefs.getString(KEY_ENGINE, ENGINE_OFFLINE) ?: ENGINE_OFFLINE
        set(value) = prefs.edit().putString(KEY_ENGINE, value).apply()

    /** Auto proper-noun extraction costs one extra model call; let the user opt out. */
    var autoGlossary: Boolean
        get() = prefs.getBoolean(KEY_AUTO_GLOSSARY, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_GLOSSARY, value).apply()

    fun preset(): TranslationPreset = TranslationPresets.byId(presetId)

    /** Concrete base URL: the user's override, otherwise the preset default. */
    fun effectiveBaseUrl(): String =
        baseUrl.ifBlank { preset().baseUrl }

    fun effectiveModel(): String =
        model.ifBlank { preset().defaultModel }

    fun apiKey(): String {
        if (ApiKeyMemory.value.isNotBlank()) return ApiKeyMemory.value
        if (!saveKeyOnDevice) return ""
        return prefs.getString(KEY_API_KEY, "").orEmpty()
    }

    fun setApiKey(key: String) {
        ApiKeyMemory.value = key.trim()
        if (saveKeyOnDevice) {
            prefs.edit().putString(KEY_API_KEY, key.trim()).apply()
        } else {
            prefs.edit().remove(KEY_API_KEY).apply()
        }
    }

    fun clearApiKey() {
        ApiKeyMemory.value = ""
        prefs.edit().remove(KEY_API_KEY).apply()
    }

    companion object {
        const val ENGINE_OFFLINE = "offline"
        const val ENGINE_REMOTE = "remote"
        const val KEY_PRESET = "preset_id"
        const val KEY_BASE_URL = "base_url"
        const val KEY_MODEL = "model"
        const val KEY_SAVE_KEY = "save_key"
        const val KEY_AUTO_GLOSSARY = "auto_glossary"
        const val KEY_GENERATE_TRANSLATE = "generate_translate"
        const val KEY_ENGINE = "engine"
        const val KEY_API_KEY = "api_key"
    }
}

/** Process-lifetime key storage, so the default never touches disk. */
object ApiKeyMemory {
    var value: String = ""
}
