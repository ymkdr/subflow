package com.subflow.app.data

/**
 * SF-402: which streaming model serves a live-caption language.
 *
 * Chinese uses the small 25 MB zipformer; Japanese/English use the optional
 * ~340 MB multilingual model, downloaded on demand only.
 */
object LiveModelSelection {

    fun specFor(language: AsrLanguage): ModelSpec? = when (language) {
        AsrLanguage.ZH -> ModelCatalog.STREAMING_ZIPFORMER_ZH
        AsrLanguage.JA, AsrLanguage.EN -> ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL
        else -> null
    }
}
