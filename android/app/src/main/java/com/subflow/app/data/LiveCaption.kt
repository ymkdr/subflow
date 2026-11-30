package com.subflow.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Latest live-caption text, shared by the capture service and the UI. */
data class LiveCaption(
    val finals: List<String> = emptyList(),
    val partial: String = "",
    val updatedAtMs: Long = 0L,
)

object LiveCaptionHub {
    private val _state = MutableStateFlow(LiveCaption())
    val state: StateFlow<LiveCaption> = _state.asStateFlow()

    fun onUpdates(updates: List<StreamingUpdate>) {
        if (updates.isEmpty()) return
        val current = _state.value
        var finals = current.finals
        var partial = current.partial
        for (update in updates) {
            if (update.isFinal) {
                finals = (finals + update.text).takeLast(4)
                partial = ""
            } else {
                partial = update.text
            }
        }
        _state.value = LiveCaption(finals, partial, System.currentTimeMillis())
    }

    fun reset() {
        _state.value = LiveCaption()
    }
}
