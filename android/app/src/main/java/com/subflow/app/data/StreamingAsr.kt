package com.subflow.app.data

/** One live recognition step. Partials update in place; finals are committed. */
data class StreamingUpdate(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val isFinal: Boolean,
)

/**
 * Port over the native streaming recognizer so the session logic stays pure
 * Kotlin and can be tested on the JVM with a fake.
 */
interface StreamingRecognizerPort {
    fun accept(samples: FloatArray, sampleRate: Int)

    /** Decodes while the model has enough new audio (sherpa `isReady`). */
    fun decodeWhileReady()

    fun text(): String
    fun isEndpoint(): Boolean
    fun reset()
    fun release()
}

/**
 * Turns a stream of partial texts into subtitle-sized segments.
 *
 * Endpoint (a real pause) or exceeding [maxSegmentMs] commits the sentence;
 * everything else is a partial update the UI can show in grey.
 */
class StreamingSegmentAssembler(private val maxSegmentMs: Long = 10_000L) {

    var segmentStartMs: Long = 0L
        private set

    fun partial(text: String, nowMs: Long): StreamingUpdate? {
        if (text.isBlank()) return null
        return StreamingUpdate(text, segmentStartMs, nowMs, false)
    }

    fun final(text: String, nowMs: Long): StreamingUpdate? {
        val update = if (text.isBlank()) null else StreamingUpdate(text, segmentStartMs, nowMs, true)
        segmentStartMs = nowMs
        return update
    }

    fun shouldFinalize(nowMs: Long): Boolean = nowMs - segmentStartMs >= maxSegmentMs
}

/**
 * Feeds 16 kHz mono samples to a [StreamingRecognizerPort] and emits updates.
 *
 * Text is per-stream cumulative in sherpa, so a reset after every endpoint
 * keeps each update scoped to the current sentence.
 */
class StreamingSessionCore(
    private val port: StreamingRecognizerPort,
    private val sampleRate: Int = 16_000,
    private val assembler: StreamingSegmentAssembler = StreamingSegmentAssembler(),
) : AutoCloseable {

    private var fedSamples = 0L
    private var lastPartial = ""

    fun accept(samples: FloatArray): List<StreamingUpdate> {
        if (samples.isEmpty()) return emptyList()
        port.accept(samples, sampleRate)
        fedSamples += samples.size
        port.decodeWhileReady()
        val nowMs = assembler.segmentStartMs + fedSamples * 1000L / sampleRate
        val text = port.text()
        val updates = ArrayList<StreamingUpdate>(2)
        if (port.isEndpoint() || assembler.shouldFinalize(nowMs)) {
            assembler.final(text, nowMs)?.let { updates += it }
            port.reset()
            fedSamples = 0L
            lastPartial = ""
        } else if (text.isNotBlank() && text != lastPartial) {
            lastPartial = text
            assembler.partial(text, nowMs)?.let { updates += it }
        }
        return updates
    }

    override fun close() {
        runCatching { port.release() }
    }
}
