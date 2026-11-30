package com.subflow.app.data

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File

/**
 * SF-401: records the audio OTHER apps are playing (AudioPlaybackCapture).
 *
 * The capture arrives in the device mix format (usually 48 kHz stereo PCM16)
 * and is downmixed + resampled to the 16 kHz mono WAV the ASR pipeline already
 * speaks, so no decoder or FFmpeg is needed for this path.
 *
 * Known limits (system-enforced, not bugs): apps that set
 * allowAudioPlaybackCapture=false, DRM/protected audio and
 * USAGE_VOICE_COMMUNICATION (calls) produce silence.
 */
/** @see AudioPlaybackCaptureConfiguration (API 29+). */
@SuppressLint("MissingPermission")
class SystemAudioRecorder(
    private val projection: MediaProjection,
    private val target: File,
    private val sampleRate: Int = 48_000,
) {
    private val writer = WavWriter(target, 16_000)
    private val resampler = LinearResampler(sampleRate, 16_000)
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    /** RMS of the last buffer, 0..1. Used for the "is it actually capturing?" hint. */
    @Volatile
    var level: Float = 0f
        private set

    /** Optional SF-402 hook: receives the 16 kHz mono buffer as it is written. */
    @Volatile
    var onSamples: ((FloatArray) -> Unit)? = null

    @Volatile
    private var frames16k: Long = 0L

    @Volatile
    private var lastFlushAt: Long = 0L

    val startedAtUptime: Long = SystemClock.elapsedRealtime()

    /** Caller must hold RECORD_AUDIO and be on API 29+. */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun start(): Boolean {
        val mask = AudioFormat.CHANNEL_IN_STEREO
        val channels = 2
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            mask,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            Log.e(TAG, "minBuffer=" + minBuffer)
            return false
        }
        val capture = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid())
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(mask)
            .build()
        val created = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(minBuffer * 4)
                .setAudioPlaybackCaptureConfig(capture)
                .build()
        }.getOrNull()
        if (created == null || created.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord not initialized")
            created?.release()
            return false
        }
        record = created
        running = true
        return runCatching {
            created.startRecording()
            thread = Thread({ loop(created, channels) }, "subflow-system-audio").apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
            true
        }.getOrElse {
            Log.e(TAG, "startRecording failed", it)
            running = false
            created.release()
            record = null
            false
        }
    }

    private fun loop(recorder: AudioRecord, channels: Int) {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        val buffer = ShortArray(4096)
        while (running) {
            val read = runCatching {
                recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
            }.getOrDefault(-1)
            if (read <= 0) continue
            val frames = read / channels
            if (frames <= 0) continue
            val mono = FloatArray(frames)
            var energy = 0.0
            for (frame in 0 until frames) {
                var sum = 0f
                for (channel in 0 until channels) {
                    sum += buffer[frame * channels + channel] / 32768f
                }
                val sample = sum / channels
                mono[frame] = sample
                energy += sample.toDouble() * sample
            }
            level = kotlin.math.sqrt(energy / frames).toFloat()
            val resampled = resampler.process(mono)
            if (resampled.isNotEmpty()) {
                writer.write(resampled)
                frames16k += resampled.size
                onSamples?.invoke(resampled)
            }
            val now = SystemClock.elapsedRealtime()
            if (now - lastFlushAt >= FLUSH_INTERVAL_MS) {
                lastFlushAt = now
                runCatching { writer.flush() }
                Log.i(TAG, "captured ms=" + durationMs() + " bytes=" + target.length())
            }
        }
    }

    /** Stops the loop, releases the recorder and patches the WAV header. */
    fun stop() {
        if (!running && record == null) return
        running = false
        runCatching { record?.stop() }
        runCatching { thread?.join(2_000) }
        thread = null
        runCatching { record?.release() }
        record = null
        runCatching { writer.close() }
        Log.i(TAG, "stopped ms=" + durationMs() + " bytes=" + target.length() + " level=" + level)
    }

    fun durationMs(): Long = frames16k * 1000L / 16_000L

    private companion object {
        const val TAG = "SystemAudioRecorder"
        const val FLUSH_INTERVAL_MS = 5_000L
    }
}
