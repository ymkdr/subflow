package com.subflow.app.data

import android.content.Context
import android.util.Log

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
        strongBackgroundAudio: Boolean = false,
    ): AsrEngine {
        if (!ModelManager.isInstalled(context, spec)) {
            throw AsrUnavailableException(spec.displayName + " 尚未安装。")
        }
        // Validates the language before any native work happens.
        spec.requireLanguage(language)
        val segmenter = selectSegmenter(context, strongBackgroundAudio)

        return try {
            when (spec.family) {
                ModelFamily.PARAFORMER,
                ModelFamily.SENSEVOICE,
                -> SherpaAsrEngine(
                    spec = spec,
                    modelDir = ModelManager.modelDir(context, spec),
                    requestedLanguage = language,
                    segmenter = segmenter,
                )

                ModelFamily.WHISPER,
                -> throw AsrUnavailableException(
                    spec.displayName + " 引擎尚未接入，计划在 D5 按需实现。",
                )

                ModelFamily.STREAMING_ZIPFORMER,
                -> throw AsrUnavailableException(
                    spec.displayName + " 只用于实时字幕，不支持批量生成。",
                )
            }
        } catch (t: Throwable) {
            // The engine never took ownership of the segmenter.
            segmenter.release()
            throw t
        }
    }

    /**
     * Strong-background mode is experimental, so a missing asset or a linker
     * problem must degrade to the shipped energy VAD instead of failing the
     * whole generation. The fallback is visible in logcat and in the report.
     */
    private fun selectSegmenter(context: Context, strong: Boolean): SpeechSegmenter {
        if (!strong) return EnergySpeechSegmenter
        return runCatching { SileroSpeechSegmenter(context) }
            .onFailure { Log.w("AsrEngineFactory", "Silero VAD unavailable, using energy VAD", it) }
            .getOrElse { EnergySpeechSegmenter }
    }
}