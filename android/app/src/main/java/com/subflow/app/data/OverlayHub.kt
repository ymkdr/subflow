package com.subflow.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the system overlay is doing, shared between service and UI. */
sealed interface OverlayStatus {
    data object Idle : OverlayStatus
    data class Showing(
        val projectName: String,
        val paused: Boolean,
        val delayMs: Long,
    ) : OverlayStatus
}

object OverlayHub {
    private val _status = MutableStateFlow<OverlayStatus>(OverlayStatus.Idle)
    val status: StateFlow<OverlayStatus> = _status.asStateFlow()

    fun publish(status: OverlayStatus) {
        _status.value = status
    }
}
