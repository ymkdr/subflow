package com.subflow.app.data

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/**
 * Adapter from sherpa-onnx `OnlineRecognizer` to [StreamingRecognizerPort].
 *
 * This is the only file that touches the streaming native API. The model is a
 * zipformer transducer (encoder/decoder/joiner + tokens); SenseVoice has no
 * streaming variant, which is why live captions need their own 25 MB model.
 */
class SherpaStreamingRecognizer private constructor(
    private val recognizer: OnlineRecognizer,
    private val stream: OnlineStream,
) : StreamingRecognizerPort {

    override fun accept(samples: FloatArray, sampleRate: Int) {
        stream.acceptWaveform(samples, sampleRate)
    }

    override fun decodeWhileReady() {
        while (recognizer.isReady(stream)) {
            recognizer.decode(stream)
        }
    }

    override fun text(): String = recognizer.getResult(stream).text

    override fun isEndpoint(): Boolean = recognizer.isEndpoint(stream)

    override fun reset() {
        recognizer.reset(stream)
    }

    override fun release() {
        runCatching { stream.release() }
        runCatching { recognizer.release() }
    }

    companion object {
        private const val TAG = "SherpaStreaming"

        /** Returns null when the model is not installed or native init fails. */
        fun open(
            context: Context,
            spec: ModelSpec = ModelCatalog.STREAMING_ZIPFORMER_ZH,
        ): SherpaStreamingRecognizer? {
            if (!ModelManager.isInstalled(context, spec)) return null
            val dir = ModelManager.modelDir(context, spec)
            fun path(prefix: String): String {
                val name = spec.requiredFiles
                    .map { it.name }
                    .firstOrNull { it.startsWith(prefix) }
                    ?: error("模型缺少 " + prefix + " 文件")
                return File(dir, name).absolutePath
            }
            val config = OnlineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
                modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = path("encoder"),
                        decoder = path("decoder"),
                        joiner = path("joiner"),
                    ),
                    tokens = File(dir, "tokens.txt").absolutePath,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                    modelType = spec.onlineModelType,
                    modelingUnit = spec.modelingUnit,
                    bpeVocab = if (spec.bpeVocabFile.isNotBlank()) {
                        File(dir, spec.bpeVocabFile).absolutePath
                    } else {
                        ""
                    },
                ),
                // Pause ~0.6 s ends a sentence; 8 s caps very long speech.
                endpointConfig = EndpointConfig(
                    rule1 = EndpointRule(false, 0.6f, 0f),
                    rule2 = EndpointRule(true, 0.6f, 0f),
                    rule3 = EndpointRule(false, 0f, 8f),
                ),
                enableEndpoint = true,
                decodingMethod = "greedy_search",
            )
            return runCatching {
                // Null AssetManager = absolute file paths (same rule as offline).
                // Passing assets makes sherpa reject absolute paths and abort.
                val recognizer = OnlineRecognizer(null, config)
                SherpaStreamingRecognizer(recognizer, recognizer.createStream(""))
            }.onFailure {
                Log.e(TAG, "failed to init streaming recognizer", it)
            }.getOrNull()
        }
    }
}
