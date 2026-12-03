@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.subflow.app.data

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/**
 * B39: gain and delay over 16-bit PCM.
 *
 * Gain multiplies samples and soft-clips at the 16-bit range. Delay inserts
 * silence at the start (positive) or drops the first samples (negative), which
 * is enough to line up an out-of-sync audio track without touching the video.
 */
class GainAudioProcessor(private val gainProvider: () -> Float) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val gain = gainProvider()
        if (gain == 1f) {
            val size = inputBuffer.remaining()
            val out = replaceOutputBuffer(size)
            out.put(inputBuffer)
            out.flip()
            return
        }
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        while (inputBuffer.remaining() >= 2) {
            val sample = inputBuffer.short.toInt()
            val boosted = (sample * gain).toInt().coerceIn(-32768, 32767)
            out.putShort(boosted.toShort())
        }
        out.flip()
    }
}

class DelayAudioProcessor(private val delayMsProvider: () -> Int) : BaseAudioProcessor() {

    private var pendingSamples = 0
    private var silenceWritten = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val delayMs = delayMsProvider()
        val rate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        pendingSamples = (rate.toLong() * delayMs / 1000L).toInt() * channels
        silenceWritten = false
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (pendingSamples < 0) {
            // Negative delay: drop the first samples so sound comes earlier.
            val dropBytes = minOf(-pendingSamples * 2, inputBuffer.remaining())
            inputBuffer.position(inputBuffer.position() + dropBytes)
            pendingSamples += dropBytes / 2
            if (!inputBuffer.hasRemaining()) return
        }
        if (!silenceWritten && pendingSamples > 0) {
            val silenceBytes = pendingSamples * 2
            val out = replaceOutputBuffer(silenceBytes + inputBuffer.remaining())
            repeat(silenceBytes / 2) { out.putShort(0) }
            out.put(inputBuffer)
            out.flip()
            pendingSamples = 0
            silenceWritten = true
            return
        }
        val out = replaceOutputBuffer(inputBuffer.remaining())
        out.put(inputBuffer)
        out.flip()
    }
}
