// Vendored from sherpa-onnx's official Kotlin API (Apache-2.0).
//
// The sherpa AAR used by this app ships the native Silero VAD symbols
// (Java_com_k2fsa_sherpa_onnx_Vad_*) but omits these Kotlin bindings from its
// classes.jar. Declaring them in the same package is enough for JNI symbol
// lookup, so strong-background mode gets a VAD without a second ONNX runtime.
package com.k2fsa.sherpa.onnx

import android.content.res.AssetManager

data class SileroVadModelConfig(
    var model: String = "",
    var threshold: Float = 0.5F,
    var minSilenceDuration: Float = 0.25F,
    var minSpeechDuration: Float = 0.25F,
    var windowSize: Int = 512,
    var maxSpeechDuration: Float = 5.0F,
)

data class TenVadModelConfig(
    var model: String = "",
    var threshold: Float = 0.5F,
    var minSilenceDuration: Float = 0.25F,
    var minSpeechDuration: Float = 0.25F,
    var windowSize: Int = 256,
    var maxSpeechDuration: Float = 5.0F,
)

data class VadModelConfig(
    var sileroVadModelConfig: SileroVadModelConfig = SileroVadModelConfig(),
    var tenVadModelConfig: TenVadModelConfig = TenVadModelConfig(),
    var sampleRate: Int = 16000,
    var numThreads: Int = 1,
    var provider: String = "cpu",
    var debug: Boolean = false,
)

// Match the native signature exactly: start is an int32 sample index.
class SpeechSegment(val start: Int, val samples: FloatArray)

class Vad(
    assetManager: AssetManager? = null,
    var config: VadModelConfig,
) {
    private var ptr: Long

    init {
        ptr = if (assetManager != null) {
            newFromAsset(assetManager, config)
        } else {
            newFromFile(config)
        }
        require(ptr != 0L) { "Invalid VadConfig: failed to create native Vad" }
    }

    fun release() {
        if (ptr != 0L) {
            delete(ptr)
            ptr = 0L
        }
    }

    fun acceptWaveform(samples: FloatArray) = acceptWaveform(ptr, samples)

    fun empty(): Boolean = empty(ptr)

    fun pop() = pop(ptr)

    fun front(): SpeechSegment = front(ptr)

    fun isSpeechDetected(): Boolean = isSpeechDetected(ptr)

    fun flush() = flush(ptr)

    fun reset() = reset(ptr)

    private external fun delete(ptr: Long)

    private external fun newFromAsset(assetManager: AssetManager, config: VadModelConfig): Long

    private external fun newFromFile(config: VadModelConfig): Long

    private external fun acceptWaveform(ptr: Long, samples: FloatArray)

    private external fun empty(ptr: Long): Boolean

    private external fun pop(ptr: Long)

    private external fun front(ptr: Long): SpeechSegment

    private external fun isSpeechDetected(ptr: Long): Boolean

    private external fun flush(ptr: Long)

    private external fun reset(ptr: Long)

    companion object {
        init {
            System.loadLibrary("sherpa-onnx-jni")
        }
    }
}
