package com.subflow.app.data

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.io.File
import java.util.concurrent.CancellationException

/**
 * Offline sherpa-onnx engine.
 *
 * The model package is a directory (see [ModelManager]); it is intentionally
 * not bundled in the APK. Only the Paraformer branch is wired today; the
 * SenseVoice / Whisper branches land in D2.
 */
class SherpaAsrEngine(
    override val spec: ModelSpec,
    modelDir: File,
    requestedLanguage: AsrLanguage = spec.defaultLanguage,
    private val segmenter: SpeechSegmenter = EnergySpeechSegmenter,
) : AsrEngine {

    private val language: AsrLanguage = spec.requireLanguage(requestedLanguage)
    private val recognizer: OfflineRecognizer
    private var released = false

    init {
        for (file in spec.requiredFiles) {
            val installed = File(modelDir, file.name)
            require(installed.isFile) { "缺少模型文件：" + installed.absolutePath }
        }

        val modelConfig = when (spec.family) {
            ModelFamily.PARAFORMER -> OfflineModelConfig(
                paraformer = OfflineParaformerModelConfig(
                    model = File(modelDir, spec.requiredFiles[0].name).absolutePath,
                ),
                tokens = File(modelDir, "tokens.txt").absolutePath,
                numThreads = spec.numThreads,
                debug = false,
                provider = "cpu",
            )

            ModelFamily.SENSEVOICE -> OfflineModelConfig(
                senseVoice = OfflineSenseVoiceModelConfig(
                    model = File(modelDir, spec.requiredFiles[0].name).absolutePath,
                    language = language.sherpaCodeFor(ModelFamily.SENSEVOICE),
                    useInverseTextNormalization = spec.supportsInverseTextNormalization,
                ),
                tokens = File(modelDir, "tokens.txt").absolutePath,
                numThreads = spec.numThreads,
                debug = false,
                provider = "cpu",
            )

            ModelFamily.WHISPER -> throw AsrUnavailableException(
                spec.displayName + " 引擎尚未接入，计划在 D5 按需实现。",
            )

            ModelFamily.STREAMING_ZIPFORMER -> throw AsrUnavailableException(
                spec.displayName + " 只用于实时字幕，不支持批量生成。",
            )
        }

        val config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
            modelConfig = modelConfig,
            decodingMethod = "greedy_search",
        )
        // Null AssetManager means "use absolute file paths". Passing assets
        // here makes sherpa try to resolve tokens.txt as an asset and fail.
        recognizer = OfflineRecognizer(null, config)
    }

    @Synchronized
    override fun transcribe(request: AsrRequest): AsrResult {
        checkCancelled(request)
        val wav = WavReader(request.wavFile)
        try {
            // Progress has two phases: scanning the file (fast) and then
            // recognizing each chunk (slow). Reporting only the scan made the
            // bar jump from 80% to 100% at the end.
            val chunks = segmenter.detect(wav) { p -> request.onProgress(p * 0.35f) }
            val segments = mutableListOf<AsrSegment>()
            request.resume?.let { resume ->
                segments += resume.segments
                if (chunks.isNotEmpty() && resume.doneChunks > 0) {
                    request.onProgress(0.35f + 0.65f * resume.doneChunks / chunks.size)
                }
            }
            var detected: AsrLanguage? = null
            var lastTokenTimestamps: List<Float> = emptyList()
            chunks.forEachIndexed { index, chunk ->
                checkCancelled(request)
                // Already recognized before the process died.
                if (request.resume != null && index < request.resume.doneChunks) {
                    return@forEachIndexed
                }
                val samples = wav.read(
                    chunk.startSample,
                    (chunk.endSample - chunk.startSample).toInt(),
                )
                if (samples.isEmpty()) return@forEachIndexed
                val recognized = recognize(samples, wav.sampleRate)
                request.onProgress(0.35f + 0.65f * (index + 1) / chunks.size)
                if (recognized.timestamps.isNotEmpty()) {
                    lastTokenTimestamps = recognized.timestamps
                }
                if (recognized.lang != null) detected = detected ?: recognized.lang
                if (recognized.text.isNotBlank()) {
                    // Display uses the speech bounds, not the padded ones:
                    // the 200 ms pre-roll is for the recognizer only.
                    val cueStart = chunk.speechStartMs(wav.sampleRate)
                    val cueEnd = (chunk.speechEndMs(wav.sampleRate) + VadSegmenter.CUE_TAIL_MS)
                        .coerceAtMost(chunk.endMs(wav.sampleRate))
                    segments += AsrSegment(
                        startMs = cueStart,
                        endMs = cueEnd,
                        text = recognized.text,
                        lang = recognized.lang
                            ?: language.takeIf { it != AsrLanguage.AUTO },
                    )
                }
                // Persist progress after every chunk (the service writes it).
                request.onCheckpoint(index + 1, segments.toList())
            }
            // SenseVoice's C++ API reports the language, but the Android
            // binding returns an empty string, so fall back to a script guess.
            val detectedLanguage = detected
                ?: LanguageDetector.detect(segments.joinToString(" ") { it.text })
            val tagged = segments.map { segment ->
                if (segment.lang == null) segment.copy(lang = detectedLanguage) else segment
            }
            return AsrResult(
                segments = AsrSegmentMerger.merge(tagged, maxGapMs = segmenter.mergeGapMs),
                detectedLanguage = detectedLanguage,
            ).also { result ->
                result.lastTokenTimestamps = lastTokenTimestamps
            }
        } finally {
            wav.close()
        }
    }

    @Synchronized
    override fun release() {
        if (released) return
        released = true
        recognizer.release()
        segmenter.release()
    }

    private fun checkCancelled(request: AsrRequest) {
        if (request.shouldStop()) throw CancellationException("已取消")
    }

    private data class Recognized(
        val text: String,
        val lang: AsrLanguage?,
        val tokens: Int,
        val timestamps: List<Float>,
    )

    private fun recognize(samples: FloatArray, sampleRate: Int): Recognized {
        val stream = recognizer.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            recognizer.decode(stream)
            val result = recognizer.getResult(stream)
            Recognized(
                text = normalize(result.text),
                lang = AsrLanguage.fromSherpaCode(result.lang),
                tokens = result.tokens.size,
                timestamps = result.timestamps?.toList() ?: emptyList(),
            )
        } finally {
            stream.release()
        }
    }

    private fun normalize(raw: String): String {
        var text = raw.replace(Regex("\\s+"), " ").trim()
        text = text.replace(Regex("(?<=[\\u4e00-\\u9fff])\\s+(?=[\\u4e00-\\u9fff])"), "")
        return text
    }
}
