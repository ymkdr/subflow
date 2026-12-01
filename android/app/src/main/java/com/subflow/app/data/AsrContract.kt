package com.subflow.app.data

import java.io.File

/**
 * Language tag understood by the app.
 *
 * [sherpaCode] is the code sherpa-onnx expects when an engine takes an
 * explicit language (SenseVoice / Whisper). Paraformer ignores it because
 * its model is language-fixed.
 */
enum class AsrLanguage(
    val displayName: String,
    val sherpaCode: String,
    val isCjk: Boolean,
) {
    AUTO("自动检测", "auto", false),
    ZH("中文", "zh", true),
    EN("英语", "en", false),
    JA("日语", "ja", true),
    KO("韩语", "ko", true),
    YUE("粤语", "yue", true),
    ;

    /**
     * Language argument for the sherpa model config.
     *
     * Whisper treats an empty string as "detect the language"; SenseVoice
     * takes the literal "auto". Paraformer has no such knob.
     */
    fun sherpaCodeFor(family: ModelFamily): String = when (family) {
        ModelFamily.PARAFORMER -> ""
        ModelFamily.SENSEVOICE -> sherpaCode
        ModelFamily.WHISPER -> if (this == AUTO) "" else sherpaCode
        ModelFamily.STREAMING_ZIPFORMER -> ""
    }

    companion object {
        /** Maps a language reported by an engine back to the enum, or null. */
        fun fromSherpaCode(code: String?): AsrLanguage? {
            val normalized = code?.trim()?.lowercase().orEmpty()
            if (normalized.isEmpty()) return null
            return AsrLanguage.entries.firstOrNull { it.sherpaCode == normalized }
        }
    }
}

/**
 * One recognized utterance. Timing is anchored to the VAD segment, not to
 * per-word timestamps, so it stays stable for subtitle building.
 */
data class AsrSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val lang: AsrLanguage? = null,
)

/** Where a previous run stopped, so recognition can continue. */
data class AsrResume(
    val doneChunks: Int,
    val segments: List<AsrSegment>,
)

/** Everything an engine needs for one transcription run. */
data class AsrRequest(
    val wavFile: File,
    val language: AsrLanguage = AsrLanguage.AUTO,
    val onProgress: (Float) -> Unit = {},
    val resume: AsrResume? = null,
    /** Called after each chunk with all segments so far, for checkpointing. */
    val onCheckpoint: (doneChunks: Int, segments: List<AsrSegment>) -> Unit = { _, _ -> },
    /**
     * Checked between chunks. Native decode cannot be interrupted, so the
     * engine must finish the current chunk and then stop instead of having
     * its recognizer released mid-decode (that caused a native crash on
     * 2026-12-01 when the user cancelled during ASR).
     */
    val shouldStop: () -> Boolean = { false },
)

data class AsrResult(
    val segments: List<AsrSegment>,
    val detectedLanguage: AsrLanguage? = null,
) {
    /**
     * Word/character timings from the last recognized segment, when the
     * engine provides them. Empty for engines that only return text.
     * Kept for aligning subtitles inside a segment later.
     */
    var lastTokenTimestamps: List<Float> = emptyList()
}

/**
 * Contract between the subtitle pipeline and a speech model.
 *
 * Implementations own native resources; [release] must always be called.
 * This interface deliberately knows nothing about Android or sherpa-onnx so
 * that the pipeline and tests can run without a device.
 */
interface AsrEngine {
    val spec: ModelSpec

    fun transcribe(request: AsrRequest): AsrResult

    fun release()
}

/** Raised when a model or language cannot be served yet. */
class AsrUnavailableException(message: String) : IllegalStateException(message)
