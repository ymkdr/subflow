package com.subflow.app.data

import android.content.Context
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * SF-402: runs the streaming recognizer off the audio thread.
 *
 * The capture thread only copies samples into a small bounded queue; if the
 * device cannot keep up, older audio is dropped instead of stalling capture.
 */
class LiveCaptionEngine(
    context: Context,
    spec: ModelSpec = ModelCatalog.STREAMING_ZIPFORMER_ZH,
) : AutoCloseable {

    private val queue = ArrayBlockingQueue<FloatArray>(8)
    private val session: StreamingSessionCore?
    private val thread: Thread?

    @Volatile
    private var running = true

    val active: Boolean get() = session != null

    init {
        val port = SherpaStreamingRecognizer.open(context, spec)
        if (port == null) {
            Log.w(TAG, "streaming model not installed; live captions off")
            session = null
            thread = null
        } else {
            val core = StreamingSessionCore(port)
            session = core
            thread = Thread({ loop(core) }, "subflow-live-caption").apply {
                isDaemon = true
                start()
            }
            Log.i(TAG, "live captions ready")
        }
    }

    fun submit(samples: FloatArray) {
        if (!active || samples.isEmpty()) return
        // offer(): drop when the recognizer is behind; never block capture.
        queue.offer(samples.copyOf())
    }

    private fun loop(core: StreamingSessionCore) {
        while (running) {
            val chunk = try {
                queue.poll(200, TimeUnit.MILLISECONDS)
            } catch (interrupted: InterruptedException) {
                break
            } ?: continue
            val updates = runCatching { core.accept(chunk) }
                .onFailure { Log.e(TAG, "decode failed", it) }
                .getOrDefault(emptyList())
            LiveCaptionHub.onUpdates(updates)
        }
        runCatching { core.close() }
    }

    override fun close() {
        running = false
        runCatching { thread?.join(1_500) }
    }

    private companion object {
        const val TAG = "LiveCaptionEngine"
    }
}
