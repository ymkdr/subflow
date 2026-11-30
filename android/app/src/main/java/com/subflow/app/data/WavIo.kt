package com.subflow.app.data

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Streaming 16-bit PCM mono WAV writer. The header is patched on close.
 */
class WavWriter(
    private val file: File,
    private val sampleRate: Int = 16_000,
) {
    private val output = BufferedOutputStream(FileOutputStream(file))
    private var dataBytes = 0L

    init {
        output.write(ByteArray(44))
    }

    fun write(samples: FloatArray) {
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in samples) {
            val clamped = sample.coerceIn(-1f, 1f)
            buffer.putShort((clamped * 32767f).toInt().toShort())
        }
        output.write(buffer.array())
        dataBytes += buffer.array().size
    }

    /**
     * Flushes buffered audio and patches the header without closing, so a
     * process death mid-recording still leaves a readable WAV (SF-401: system
     * audio capture can run for an hour; the old close-only header write left
     * 0-byte files when the service was killed).
     */
    fun flush() {
        output.flush()
        patchHeader(dataBytes)
    }

    fun close() {
        output.flush()
        output.close()
        patchHeader(dataBytes)
    }

    private fun patchHeader(bytes: Long) {
        val dataBytes = bytes
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt((36 + dataBytes).toInt())
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(1) // mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataBytes.toInt())

        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                raf.write(header.array())
            }
        }
    }
}

/**
 * Simple linear resampler that keeps its phase across decoder buffers.
 * It is intentionally small and deterministic; ASR does not need hi-fi audio.
 */
class LinearResampler(
    private val sourceRate: Int,
    private val targetRate: Int = 16_000,
) {
    private var carry: Float? = null
    private var position = 0.0

    fun process(input: FloatArray): FloatArray {
        if (input.isEmpty()) return FloatArray(0)
        if (sourceRate == targetRate) return input

        val samples = if (carry != null) {
            FloatArray(input.size + 1).also {
                it[0] = carry!!
                input.copyInto(it, 1)
            }
        } else {
            input
        }

        val step = sourceRate.toDouble() / targetRate.toDouble()
        val output = ArrayList<Float>((samples.size / step).toInt() + 2)
        var pos = position
        while (pos + 1.0 < samples.size) {
            val index = pos.toInt()
            val fraction = (pos - index).toFloat()
            output.add(samples[index] * (1f - fraction) + samples[index + 1] * fraction)
            pos += step
        }

        carry = samples.last()
        position = pos - (samples.size - 1).toDouble()
        return output.toFloatArray()
    }
}

/**
 * Reads a 16-bit PCM WAV into small windows without loading the whole file.
 */
class WavReader(private val file: File) : Closeable {

    private val raf = RandomAccessFile(file, "r")

    val sampleRate: Int
    val channels: Int
    val dataOffset: Long
    val dataBytes: Long

    init {
        val headerSize = minOf(file.length(), 1_048_576L).toInt()
        val bytes = ByteArray(headerSize)
        raf.readFully(bytes)
        require(bytes.size >= 44) { "WAV 文件过小" }
        require(String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF") { "不是有效的 WAV 文件" }
        require(String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") { "不是有效的 WAV 文件" }
        var offset = 12
        var foundData = false
        var rate = 16_000
        var channelCount = 1
        var dataStart = 0L
        var dataSize = 0L
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = ByteBuffer.wrap(bytes, offset + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xffffffffL
            when (id) {
                "fmt " -> {
                    val fmt = ByteBuffer.wrap(bytes, offset + 8, minOf(size.toInt(), 16))
                        .order(ByteOrder.LITTLE_ENDIAN)
                    fmt.short // audio format
                    channelCount = fmt.short.toInt()
                    rate = fmt.int
                    fmt.int // byte rate
                    fmt.short // block align
                    fmt.short // bits per sample
                }
                "data" -> {
                    dataStart = (offset + 8).toLong()
                    dataSize = minOf(size, (file.length() - dataStart).coerceAtLeast(0))
                    foundData = true
                }
            }
            offset += 8 + size.toInt()
        }
        require(foundData) { "WAV 中没有 data 块" }
        sampleRate = rate
        channels = channelCount
        dataOffset = dataStart
        dataBytes = dataSize
    }

    /** Reads up to [maxSamples] mono float samples starting at [startSample]. */
    fun read(startSample: Long, maxSamples: Int): FloatArray {
        val sampleIndex = startSample.coerceAtLeast(0)
        val bytesPerFrame = 2L * channels
        val byteStart = dataOffset + sampleIndex * bytesPerFrame
        if (byteStart >= dataOffset + dataBytes) return FloatArray(0)
        val framesLeft = ((dataOffset + dataBytes - byteStart) / bytesPerFrame).toInt()
        val frames = minOf(maxSamples, framesLeft)
        if (frames <= 0) return FloatArray(0)

        raf.seek(byteStart)
        val bytes = ByteArray(frames * bytesPerFrame.toInt())
        raf.readFully(bytes)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val output = FloatArray(frames)
        for (frame in 0 until frames) {
            var sum = 0f
            for (channel in 0 until channels) {
                sum += buffer.short / 32768f
            }
            output[frame] = sum / channels
        }
        return output
    }

    override fun close() {
        raf.close()
    }

    fun durationMs(): Long = (dataBytes / (2L * channels) * 1000L) / sampleRate
}
