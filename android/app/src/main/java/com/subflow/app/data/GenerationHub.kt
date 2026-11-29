package com.subflow.app.data

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where the current generation is. Shared between the foreground service
 * (which does the work) and the UI (which only renders it), so leaving the
 * screen no longer kills the job.
 */
sealed interface GenerationStatus {
    data object Idle : GenerationStatus
    data class Running(val stage: String, val progress: Float) : GenerationStatus
    /**
     * [videoUri] identifies which video produced these cues. Comparing it with
     * "the video the user just picked" is not enough: the service sets
     * lastVideoUri as soon as a new job starts, so a stale Done would look new.
     */
    data class Done(
        val cues: List<SubtitleCue>,
        val note: String? = null,
        val videoUri: String? = null,
    ) : GenerationStatus
    data class Failed(val message: String) : GenerationStatus
}

object GenerationHub {
    private val _status = MutableStateFlow<GenerationStatus>(GenerationStatus.Idle)
    val status: StateFlow<GenerationStatus> = _status.asStateFlow()

    /**
     * Auto-navigation to the progress screen is useful when the user taps the
     * notification, but it must not trap them after they press Back. Backing out
     * clears this flag; a new job or a notification tap sets it again.
     */
    private val _autoOpenRunning = MutableStateFlow(true)
    val autoOpenRunning: StateFlow<Boolean> = _autoOpenRunning.asStateFlow()

    fun onUserLeftRunningScreen() {
        _autoOpenRunning.value = false
    }

    fun onUserRequestedRunningScreen() {
        _autoOpenRunning.value = true
    }

    fun onNewGenerationStarted() {
        _autoOpenRunning.value = true
    }

    /** What was being generated, so the UI can reopen the result later. */
    var lastVideoUri: Uri? = null
    var lastVideoName: String = ""
    var lastAudioOnly: Boolean = false

    /** True once the UI has opened the finished result. */
    var resultConsumed: Boolean = false

    fun publish(status: GenerationStatus) {
        if (status is GenerationStatus.Running) resultConsumed = false
        _status.value = status
    }

    fun reset() {
        _status.value = GenerationStatus.Idle
    }
}