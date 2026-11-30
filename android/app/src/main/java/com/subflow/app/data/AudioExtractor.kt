package com.subflow.app.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CancellationException

object AudioExtractor {

    data class Result(
        val wavFile: File,
        val durationMs: Long,
    )

    private const val TARGET_RATE = 16_000

    /** 30 s without a decoded buffer means the platform decoder stalled. */
    private const val STALL_TIMEOUT_MS = 30_000L

    fun extract(
        context: Context,
        uri: Uri,
        output: File,
        onProgress: (Float) -> Unit = {},
        /** Lets the service stop a blocking decoder when the job is cancelled. */
        shouldStop: () -> Boolean = { false },
    ): Result {
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var writer: WavWriter? = null
        try {
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r")
            if (afd != null) {
                afd.use {
                    extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            } else {
                extractor.setDataSource(context, uri, null)
            }

            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = candidate
                    break
                }
            }
            require(audioTrack >= 0 && format != null) { "这个文件没有可用的音轨" }
            extractor.selectTrack(audioTrack)

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else {
                0L
            }

            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            // SF-405: a codec the ROM does not ship (AC-3/DTS/rare MKV) fails
            // here; say so instead of surfacing a raw MediaCodec error.
            val codec = runCatching { MediaCodec.createDecoderByType(mime) }.getOrElse {
                throw UnsupportedAudioFormatException(
                    "系统没有 " + mime + " 的音轨解码器（冷门编码或容器）。",
                )
            }
            decoder = codec
            runCatching { codec.configure(format, null, null, 0) }.onFailure {
                codec.release()
                decoder = null
                throw UnsupportedAudioFormatException(
                    "系统无法解码 " + mime + " 音轨（冷门编码或容器）。",
                )
            }
            codec.start()

            val wavWriter = WavWriter(output, TARGET_RATE)
            writer = wavWriter
            var resampler = if (sampleRate == TARGET_RATE) null else LinearResampler(sampleRate, TARGET_RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = -1
            var lastActivity = System.currentTimeMillis()

            while (!outputDone) {
                if (shouldStop()) throw CancellationException("已取消")
                if (System.currentTimeMillis() - lastActivity > STALL_TIMEOUT_MS) {
                    throw IllegalStateException(
                        "音轨解码卡住：" + (STALL_TIMEOUT_MS / 1000) +
                            " 秒没有输出。这个视频的音频编码可能不受支持。",
                    )
                }
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val input = codec.getInputBuffer(inIndex)
                        if (input == null) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, 0)
                        } else {
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                                lastActivity = System.currentTimeMillis()
                                if (durationUs > 0) {
                                    val progress = (extractor.sampleTime * 100 / durationUs).toInt()
                                    if (progress != lastProgress) {
                                        lastProgress = progress
                                        onProgress(progress / 100f)
                                    }
                                }
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        lastActivity = System.currentTimeMillis()
                        val outFormat = codec.outputFormat
                        sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channelCount = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        pcmEncoding = if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                        resampler = if (sampleRate == TARGET_RATE) null else LinearResampler(sampleRate, TARGET_RATE)
                    }
                    outIndex >= 0 -> {
                        lastActivity = System.currentTimeMillis()
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val mono = decodeToMono(buffer, channelCount, pcmEncoding)
                            val resampled = resampler?.process(mono) ?: mono
                            if (resampled.isNotEmpty()) wavWriter.write(resampled)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            codec.stop()
            codec.release()
            decoder = null
            wavWriter.close()
            writer = null
            onProgress(1f)

            val actualDuration = if (durationUs > 0) durationUs / 1000 else 0L
            return Result(output, actualDuration)
        } catch (t: Throwable) {
            // A half-written WAV must not be treated as a resumable extraction.
            runCatching { output.delete() }
            throw t
        } finally {
            runCatching { writer?.close() }
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
    }

    private fun decodeToMono(
        buffer: ByteBuffer,
        channels: Int,
        encoding: Int,
    ): FloatArray {
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        return when (encoding) {
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val floats = buffer.asFloatBuffer()
                val frames = floats.remaining() / channels
                FloatArray(frames) { frame ->
                    var sum = 0f
                    for (channel in 0 until channels) sum += floats.get(frame * channels + channel)
                    sum / channels
                }
            }
            AudioFormat.ENCODING_PCM_8BIT -> {
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                val frames = bytes.size / channels
                FloatArray(frames) { frame ->
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += ((bytes[frame * channels + channel].toInt() and 0xff) - 128) / 128f
                    }
                    sum / channels
                }
            }
            else -> {
                val shorts = buffer.asShortBuffer()
                val frames = shorts.remaining() / channels
                FloatArray(frames) { frame ->
                    var sum = 0f
                    for (channel in 0 until channels) sum += shorts.get(frame * channels + channel) / 32768f
                    sum / channels
                }
            }
        }
    }
}