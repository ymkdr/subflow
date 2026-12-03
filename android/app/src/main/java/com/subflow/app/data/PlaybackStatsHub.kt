package com.subflow.app.data

/**
 * B36: decoder statistics shared between PlaybackService (which owns the
 * ExoPlayer and can attach AnalyticsListener) and the player screen (which only
 * holds a MediaController). Both live in the same process.
 */
object PlaybackStatsHub {
    @Volatile
    var decoderName: String? = null

    @Volatile
    var droppedFrames: Int = 0

    fun reset() {
        decoderName = null
        droppedFrames = 0
    }

    fun onDecoder(name: String) {
        decoderName = name
    }

    fun onDropped(frames: Int) {
        if (frames > 0) droppedFrames += frames
    }
}
