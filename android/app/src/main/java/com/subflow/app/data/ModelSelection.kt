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

    /**
     * Preferred model for a language, degraded when it is not usable.
     *
     * Chinese prefers the small Chinese-only model, but the offline build ships
     * SenseVoice only, so "Chinese" must fall back to SenseVoice instead of
     * asking the user to download 78 MB that is not in the package.
     */
    fun resolve(language: AsrLanguage, isAvailable: (ModelSpec) -> Boolean): ModelSpec {
        val preferred = specFor(language)
        if (isAvailable(preferred)) return preferred
        val multilingual = ModelCatalog.SENSEVOICE_SMALL
        if (preferred != multilingual && isAvailable(multilingual)) return multilingual
        return preferred
    }

    /** Convenience wrapper: treats installed and bundled models as usable. */
    fun resolveFor(context: Context, language: AsrLanguage): ModelSpec =
        resolve(language) { spec ->
            ModelManager.isInstalled(context, spec) || BundledModel.isAvailable(context, spec)
        }

    fun sizeHint(language: AsrLanguage): String =
        if (language == AsrLanguage.ZH) "中文模型 · 约 78 MB" else "多语言模型 · 约 228 MB"
}

/** How the audio is cut into recognition windows. */
enum class VadMode(val label: String) {
    /** Shipped default: adaptive energy VAD. */
    ENERGY("标准"),

    /** Experimental Silero VAD for game recordings and strong music beds. */
    STRONG_BGM("强背景音"),
}

/** Remember which language and VAD mode the user picked. */
class RecognitionSettings(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_recognition", Context.MODE_PRIVATE)

    var language: AsrLanguage
        get() = runCatching {
            AsrLanguage.valueOf(prefs.getString(KEY_LANGUAGE, AsrLanguage.AUTO.name)!!)
        }.getOrDefault(AsrLanguage.AUTO)
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.name).apply()

    var vadMode: VadMode
        get() = runCatching {
            VadMode.valueOf(prefs.getString(KEY_VAD_MODE, VadMode.ENERGY.name)!!)
        }.getOrDefault(VadMode.ENERGY)
        set(value) = prefs.edit().putString(KEY_VAD_MODE, value.name).apply()

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_VAD_MODE = "vad_mode"
    }
}
