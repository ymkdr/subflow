package com.subflow.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** SF-401: what the system-audio capture service is doing. */
sealed interface CaptureStatus {
    data object Idle : CaptureStatus
    data class Recording(val elapsedMs: Long, val level: Float) : CaptureStatus
    data object Finishing : CaptureStatus
    data class Failed(val message: String) : CaptureStatus
}

object CaptureHub {
    private val _status = MutableStateFlow<CaptureStatus>(CaptureStatus.Idle)
    val status: StateFlow<CaptureStatus> = _status.asStateFlow()

    /** Set when the capture notification opens the app; consumed by the UI. */
    var openRequested: Boolean = false

    fun publish(status: CaptureStatus) {
        _status.value = status
    }
}
