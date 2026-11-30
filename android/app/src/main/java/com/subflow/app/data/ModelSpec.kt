package com.subflow.app.data

/** Engine family behind a model package. */
enum class ModelFamily(
    val displayName: String,
    val supportedLanguages: Set<AsrLanguage>,
) {
    /** Chinese-only offline Paraformer shipped since 0.2.1. */
    PARAFORMER(
        displayName = "Paraformer",
        supportedLanguages = setOf(AsrLanguage.ZH),
    ),

    /** zh/en/ja/ko/yue, reports the detected language in the result. */
    SENSEVOICE(
        displayName = "SenseVoice",
        supportedLanguages = setOf(
            AsrLanguage.AUTO,
            AsrLanguage.ZH,
            AsrLanguage.EN,
            AsrLanguage.JA,
            AsrLanguage.KO,
            AsrLanguage.YUE,
        ),
    ),

    /**
     * Streaming/online transducer (zipformer2), used for live captions only.
     * Not part of the batch generation selection.
     */
    STREAMING_ZIPFORMER(
        displayName = "流式 Zipformer",
        supportedLanguages = setOf(
            AsrLanguage.AUTO,
            AsrLanguage.ZH,
            AsrLanguage.EN,
            AsrLanguage.JA,
        ),
    ),

    /** Multilingual, word-level timestamps, slower than SenseVoice. */
    WHISPER(
        displayName = "Whisper",
        supportedLanguages = setOf(
            AsrLanguage.AUTO,
            AsrLanguage.ZH,
            AsrLanguage.EN,
            AsrLanguage.JA,
            AsrLanguage.KO,
        ),
    ),
}

/**
 * A file the model package must contain.
 *
 * [expectedBytes] is the exact size published by the model host. When set it
 * is checked, because a truncated download still parsed as a file and made the
 * native runtime abort the whole process (crash on the very first run).
 * [minBytes] is the fallback when the exact size is unknown.
 */
data class ModelFile(
    val name: String,
    val minBytes: Long = 1L,
    val expectedBytes: Long = 0L,
) {
    /** True when [actualBytes] is an acceptable size for this file. */
    fun acceptsSize(actualBytes: Long): Boolean {
        if (expectedBytes > 0L) return actualBytes == expectedBytes
        return actualBytes >= minBytes
    }
}

/**
 * Everything that differs between speech models: where the files live, which
 * languages work, how big the download is, and what the engine should do.
 *
 * Deliberately a plain data class: sherpa-onnx config types must not leak
 * into this layer, otherwise swapping the runtime (D3+) becomes a rewrite.
 */
data class ModelSpec(
    val id: String,
    val displayName: String,
    val family: ModelFamily,
    val sizeLabel: String,
    val requiredFiles: List<ModelFile>,
    /** Directory name under files/models. Kept separate to preserve installs. */
    val dirName: String = id,
    /**
     * Per-file download sources, tried in order. Domestic mirrors come first
     * so the app works without a VPN; the upstream host is the fallback.
     * Keys must match [requiredFiles].
     */
    val sources: Map<String, List<String>> = emptyMap(),
    val defaultLanguage: AsrLanguage = AsrLanguage.ZH,
    /** True when the engine reports the language it heard (SenseVoice). */
    val supportsLanguageDetection: Boolean = false,
    /** SenseVoice only: punctuation / inverse text normalization. */
    val supportsInverseTextNormalization: Boolean = false,
    val numThreads: Int = 4,
    /** False while the engine branch is not implemented yet (D2). */
    val available: Boolean = false,
    /** sherpa online model type: "zipformer" or "zipformer2". */
    val onlineModelType: String = "zipformer",
    /** BBPE models need the modeling unit and the bpe vocab file. */
    val modelingUnit: String = "",
    val bpeVocabFile: String = "",
)

/**
 * Resolves the language a run should actually use.
 *
 * "Auto" is not a language an engine can be told; without detection support
 * it degrades to the model default. A language the model cannot serve is an
 * explicit error, never a silent mis-transcription.
 */
fun ModelSpec.requireLanguage(requested: AsrLanguage): AsrLanguage {
    if (requested == AsrLanguage.AUTO) {
        return if (supportsLanguageDetection) AsrLanguage.AUTO else defaultLanguage
    }
    if (requested !in family.supportedLanguages) {
        throw AsrUnavailableException(
            displayName + " 不支持" + requested.displayName + "识别。",
        )
    }
    return requested
}

/**
 * Domestic-first download URLs for one file in the sherpa-onnx model repo.
 * hf-mirror measured ~5 MB/s from mainland China; huggingface.co is the
 * fallback for users who can reach it.
 */
private fun mirrorUrls(repo: String, file: String): List<String> = listOf(
    "https://hf-mirror.com/" + repo + "/resolve/main/" + file,
    "https://huggingface.co/" + repo + "/resolve/main/" + file,
)

object ModelCatalog {

    /** Shipped model. dirName stays "paraformer" so existing installs survive. */
    val PARAFORMER_ZH = ModelSpec(
        id = "paraformer-zh",
        displayName = "Paraformer 中文模型",
        family = ModelFamily.PARAFORMER,
        sizeLabel = "约 78 MB",
        dirName = "paraformer",
        requiredFiles = listOf(
            ModelFile("model.int8.onnx", expectedBytes = 81_828_675L),
            ModelFile("tokens.txt", expectedBytes = 75_352L),
        ),
        sources = mapOf(
            "model.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-paraformer-zh-small-2024-03-09",
                "model.int8.onnx",
            ),
            "tokens.txt" to mirrorUrls(
                "csukuangfj/sherpa-onnx-paraformer-zh-small-2024-03-09",
                "tokens.txt",
            ),
        ),
        defaultLanguage = AsrLanguage.ZH,
        supportsLanguageDetection = false,
        available = true,
    )

    /**
     * zh/en/ja/ko/yue, non-autoregressive so it is several times faster than
     * Whisper on a phone CPU. Reports the detected language per result.
     */
    val SENSEVOICE_SMALL = ModelSpec(
        id = "sensevoice-small",
        displayName = "SenseVoice 多语言模型",
        family = ModelFamily.SENSEVOICE,
        sizeLabel = "约 230 MB",
        requiredFiles = listOf(
            ModelFile("model.int8.onnx", expectedBytes = 239_233_841L),
            ModelFile("tokens.txt", expectedBytes = 315_894L),
        ),
        sources = mapOf(
            "model.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
                "model.int8.onnx",
            ),
            "tokens.txt" to mirrorUrls(
                "csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17",
                "tokens.txt",
            ),
        ),
        defaultLanguage = AsrLanguage.AUTO,
        supportsLanguageDetection = true,
        supportsInverseTextNormalization = true,
        available = true,
    )

    /**
     * SF-402 live captions. 25 MB int8 transducer; intentionally NOT part of
     * ModelSelection so batch generation keeps using Paraformer/SenseVoice.
     */
    val STREAMING_ZIPFORMER_ZH = ModelSpec(
        id = "streaming-zipformer-zh-14m",
        displayName = "流式 Zipformer 中文模型",
        family = ModelFamily.STREAMING_ZIPFORMER,
        sizeLabel = "约 25 MB",
        dirName = "streaming-zipformer-zh-14m",
        requiredFiles = listOf(
            ModelFile("encoder-epoch-99-avg-1.int8.onnx", expectedBytes = 21_621_684L),
            ModelFile("decoder-epoch-99-avg-1.int8.onnx", expectedBytes = 1_888_682L),
            ModelFile("joiner-epoch-99-avg-1.int8.onnx", expectedBytes = 1_795_562L),
            ModelFile("tokens.txt", expectedBytes = 48_697L),
        ),
        sources = mapOf(
            "encoder-epoch-99-avg-1.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23",
                "encoder-epoch-99-avg-1.int8.onnx",
            ),
            "decoder-epoch-99-avg-1.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23",
                "decoder-epoch-99-avg-1.int8.onnx",
            ),
            "joiner-epoch-99-avg-1.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23",
                "joiner-epoch-99-avg-1.int8.onnx",
            ),
            "tokens.txt" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-zh-14M-2023-02-23",
                "tokens.txt",
            ),
        ),
        defaultLanguage = AsrLanguage.ZH,
        supportsLanguageDetection = false,
        available = true,
        onlineModelType = "zipformer",
    )

    /**
     * Optional multilingual streaming model (ja/en/zh/...), ~340 MB.
     * Downloaded on demand from the domestic mirror; never bundled in the APK
     * and never fetched at install time.
     */
    val STREAMING_ZIPFORMER_MULTILINGUAL = ModelSpec(
        id = "streaming-zipformer-multilingual",
        displayName = "多语流式模型（日/英/中）",
        family = ModelFamily.STREAMING_ZIPFORMER,
        sizeLabel = "约 340 MB",
        dirName = "streaming-zipformer-multilingual",
        requiredFiles = listOf(
            ModelFile("encoder-epoch-75-avg-11-chunk-16-left-128.int8.onnx", expectedBytes = 296_583_597L),
            ModelFile("decoder-epoch-75-avg-11-chunk-16-left-128.onnx", expectedBytes = 33_837_085L),
            ModelFile("joiner-epoch-75-avg-11-chunk-16-left-128.int8.onnx", expectedBytes = 8_257_421L),
            ModelFile("tokens.txt", expectedBytes = 195_244L),
            ModelFile("bpe.model", expectedBytes = 476_049L),
        ),
        sources = mapOf(
            "encoder-epoch-75-avg-11-chunk-16-left-128.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10",
                "encoder-epoch-75-avg-11-chunk-16-left-128.int8.onnx",
            ),
            "decoder-epoch-75-avg-11-chunk-16-left-128.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10",
                "decoder-epoch-75-avg-11-chunk-16-left-128.onnx",
            ),
            "joiner-epoch-75-avg-11-chunk-16-left-128.int8.onnx" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10",
                "joiner-epoch-75-avg-11-chunk-16-left-128.int8.onnx",
            ),
            "tokens.txt" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10",
                "tokens.txt",
            ),
            "bpe.model" to mirrorUrls(
                "csukuangfj/sherpa-onnx-streaming-zipformer-ar_en_id_ja_ru_th_vi_zh-2025-02-10",
                "bpe.model",
            ),
        ),
        defaultLanguage = AsrLanguage.AUTO,
        supportsLanguageDetection = false,
        available = true,
        onlineModelType = "zipformer2",
        modelingUnit = "bbpe",
        bpeVocabFile = "bpe.model",
    )

    /** Registered as the accuracy-first fallback for D2/D5. */
    val WHISPER_BASE = ModelSpec(
        id = "whisper-base",
        displayName = "Whisper 多语言模型",
        family = ModelFamily.WHISPER,
        sizeLabel = "待测",
        requiredFiles = listOf(
            ModelFile("encoder.onnx", 1_000_000L),
            ModelFile("decoder.onnx", 1_000_000L),
            ModelFile("tokens.txt"),
        ),
        defaultLanguage = AsrLanguage.AUTO,
        supportsLanguageDetection = true,
        available = false,
    )

    val all: List<ModelSpec> = listOf(
        PARAFORMER_ZH,
        SENSEVOICE_SMALL,
        STREAMING_ZIPFORMER_ZH,
        STREAMING_ZIPFORMER_MULTILINGUAL,
        WHISPER_BASE,
    )

    /** What the app uses until the language picker exists (D4). */
    val default: ModelSpec get() = PARAFORMER_ZH

    fun byId(id: String): ModelSpec? = all.firstOrNull { it.id == id }
}
