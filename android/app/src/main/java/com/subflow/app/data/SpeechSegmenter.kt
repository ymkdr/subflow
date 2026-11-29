package com.subflow.app.data

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/**
 * Splits a 16 kHz WAV into speech windows for the recognizer.
 *
 * Two implementations exist: [EnergySpeechSegmenter] is the shipped default
 * and is tuned for dialogue-heavy video; [SileroSpeechSegmenter] is the
 * experimental strong-background mode selected in SF-307.
 */
interface SpeechSegmenter {
    /**
     * Gap (ms) below which two recognized chunks are joined. Strong-BGM mode
     * wants a shorter gap so a music bed cannot glue two speakers together.
     */
    val mergeGapMs: Long get() = 700L

    fun detect(wav: WavReader, onProgress: (Float) -> Unit = {}): List<SpeechChunk>

    fun release() {}
}

/** The shipping default: adaptive energy VAD. Behaviour is unchanged. */
object EnergySpeechSegmenter : SpeechSegmenter {
    override fun detect(wav: WavReader, onProgress: (Float) -> Unit): List<SpeechChunk> =
        VadSegmenter.detect(wav = wav, onProgress = onProgress)
}

/** One raw Silero segment, in samples at 16 kHz. */
data class RawSpeechSegment(val startSample: Long, val sampleCount: Int)

/**
 * Converts Silero's speech-only segments into [SpeechChunk]s.
 *
 * Kept pure so the timing rules can be unit-tested without the native VAD.
 */
object SileroChunkMapper {
    const val PRE_ROLL_MS = 200.0
    const val POST_ROLL_MS = 300.0
    const val MIN_SEGMENT_MS = 350.0
    const val MIN_SPEECH_MS = 250.0

    fun toChunks(
        raw: List<RawSpeechSegment>,
        sampleRate: Int,
        totalSamples: Long,
    ): List<SpeechChunk> {
        if (sampleRate <= 0 || totalSamples <= 0) return emptyList()
        val preRoll = (sampleRate * PRE_ROLL_MS / 1000.0).toLong()
        val postRoll = (sampleRate * POST_ROLL_MS / 1000.0).toLong()
        val minSegment = (sampleRate * MIN_SEGMENT_MS / 1000.0).toLong()
        val minSpeech = (sampleRate * MIN_SPEECH_MS / 1000.0).toLong()
        val chunks = mutableListOf<SpeechChunk>()
        for (segment in raw.sortedBy { it.startSample }) {
            val speechStart = segment.startSample.coerceIn(0L, totalSamples)
            val speechEnd = (segment.startSample + segment.sampleCount)
                .coerceIn(speechStart, totalSamples)
            // Judge the speech itself, not the padded window: a 100 ms music
            // blip must not become a 600 ms "utterance" after padding.
            if (speechEnd - speechStart < minSpeech) continue
            val start = (speechStart - preRoll).coerceAtLeast(0L)
            val end = (speechEnd + postRoll).coerceAtMost(totalSamples)
            if (end - start < minSegment) continue
            chunks += SpeechChunk(
                startSample = start,
                endSample = end,
                speechStartSample = speechStart,
                speechEndSample = speechEnd,
            )
        }
        return chunks
    }
}

/**
 * Silero VAD v5 from the sherpa-onnx runtime (2.2 MB ONNX asset).
 *
 * Why this and not a second ONNX runtime: the sherpa AAR already contains the
 * native Vad JNI methods; only the Kotlin declarations were missing, so the
 * per-app size cost is the model file alone. See docs/25-VAD选型spike.md.
 */
class SileroSpeechSegmenter(context: Context) : SpeechSegmenter {

    private val vad: Vad

    init {
        // Fails here (instead of mid-generation) when the asset or JNI symbol
        // is missing; the factory then falls back to the energy segmenter.
        val config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(
                model = MODEL_ASSET,
                threshold = 0.5f,
                minSilenceDuration = 0.35f,
                minSpeechDuration = 0.25f,
                windowSize = WINDOW_SAMPLES,
                maxSpeechDuration = 10.0f,
            ),
            sampleRate = SAMPLE_RATE,
            numThreads = 1,
            provider = "cpu",
            debug = false,
        )
        vad = Vad(context.assets, config)
    }

    override val mergeGapMs: Long = 350L

    override fun detect(wav: WavReader, onProgress: (Float) -> Unit): List<SpeechChunk> {
        // AudioExtractor always writes 16 kHz, but a directly imported WAV may
        // not be. Silero v5 is fixed at 16 kHz, so fall back instead of failing.
        if (wav.sampleRate != SAMPLE_RATE) {
            Log.w(TAG, "Silero VAD requires 16 kHz, got " + wav.sampleRate + "; using energy VAD")
            return EnergySpeechSegmenter.detect(wav, onProgress)
        }
        val totalSamples = wav.dataBytes / (2L * wav.channels)
        if (totalSamples <= 0) return emptyList()

        vad.reset()
        val raw = mutableListOf<RawSpeechSegment>()
        var cursor = 0L
        var lastPercent = -1
        while (cursor < totalSamples) {
            val samples = wav.read(cursor, WINDOW_SAMPLES)
            if (samples.isEmpty()) break
            vad.acceptWaveform(samples)
            cursor += samples.size
            drain(raw)
            val percent = (cursor * 100 / totalSamples).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent / 100f)
            }
        }
        vad.flush()
        drain(raw)
        onProgress(1f)
        return SileroChunkMapper.toChunks(raw, wav.sampleRate, totalSamples)
    }

    private fun drain(out: MutableList<RawSpeechSegment>) {
        while (!vad.empty()) {
            val segment = vad.front()
            out += RawSpeechSegment(segment.start.toLong(), segment.samples.size)
            vad.pop()
        }
    }

    override fun release() = vad.release()

    companion object {
        const val MODEL_ASSET = "silero_vad.onnx"
        const val SAMPLE_RATE = 16_000
        const val WINDOW_SAMPLES = 512
        private const val TAG = "SileroSpeechSegmenter"
    }
}
