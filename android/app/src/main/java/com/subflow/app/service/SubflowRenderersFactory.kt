package com.subflow.app.service

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.subflow.app.data.DelayAudioProcessor
import com.subflow.app.data.GainAudioProcessor
import kotlin.math.pow

/**
 * B39: renderers with the optional gain/delay audio processors. Rebuilt per
 * playback service, which is why the settings screen says "next video".
 */
@OptIn(UnstableApi::class)
class SubflowRenderersFactory(
    context: Context,
    private val boostDb: Int,
    private val delayMs: Int,
) : DefaultRenderersFactory(context) {

    override fun buildAudioSink(
        context: Context,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
    ): AudioSink {
        val gain = if (boostDb > 0) 10.0.pow(boostDb / 20.0).toFloat() else 1f
        val processors = mutableListOf<AudioProcessor>()
        if (gain > 1.001f) processors += GainAudioProcessor { gain }
        if (delayMs != 0) processors += DelayAudioProcessor { delayMs }
        return DefaultAudioSink.Builder(context)
            .setAudioProcessors(processors.toTypedArray())
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .build()
    }
}
