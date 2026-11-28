package com.subflow.app.data

import android.content.Context

/**
 * Picks the model for a requested language.
 *
 * Chinese can use the small Chinese-only Paraformer (78 MB); anything else
 * needs the multilingual SenseVoice model (228 MB), including "auto" because
 * only SenseVoice can report what language it heard.
 */
object ModelSelection {
    fun specFor(language: AsrLanguage): ModelSpec = when (language) {
        AsrLanguage.ZH -> ModelCatalog.PARAFORMER_ZH
        else -> ModelCatalog.SENSEVOICE_SMALL
    }

    fun sizeHint(language: AsrLanguage): String =
        if (language == AsrLanguage.ZH) "中文模型 · 约 78 MB" else "多语言模型 · 约 228 MB"
}

/** Remember which language the user picked for the next generation. */
class RecognitionSettings(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_recognition", Context.MODE_PRIVATE)

    var language: AsrLanguage
        get() = runCatching {
            AsrLanguage.valueOf(prefs.getString(KEY_LANGUAGE, AsrLanguage.AUTO.name)!!)
        }.getOrDefault(AsrLanguage.AUTO)
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.name).apply()

    private companion object {
        const val KEY_LANGUAGE = "language"
    }
}
