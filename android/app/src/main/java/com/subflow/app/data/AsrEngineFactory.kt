package com.subflow.app.data

import android.content.Context

/**
 * Builds the engine that matches a [ModelSpec].
 *
 * This is the single seam the pipeline depends on: adding SenseVoice or
 * Whisper in D2 means adding one branch here, not touching the screens.
 */
object AsrEngineFactory {

    fun create(
        context: Context,
        spec: ModelSpec = ModelCatalog.default,
        language: AsrLanguage = spec.defaultLanguage,
    ): AsrEngine {
        if (!ModelManager.isInstalled(context, spec)) {
            throw AsrUnavailableException(spec.displayName + " 尚未安装。")
        }
        // Validates the language before any native work happens.
        spec.requireLanguage(language)

        return when (spec.family) {
            ModelFamily.PARAFORMER,
            ModelFamily.SENSEVOICE,
            -> SherpaAsrEngine(
                spec = spec,
                modelDir = ModelManager.modelDir(context, spec),
                requestedLanguage = language,
            )

            ModelFamily.WHISPER,
            -> throw AsrUnavailableException(
                spec.displayName + " 引擎尚未接入，计划在 D5 按需实现。",
            )
        }
    }
}
