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

object AudioExtractor {

    data class Result(
        val wavFile: File,
        val durationMs: Long,
    )

    private const val TARGET_RATE = 16_000

    fun extract(
        context: Context,
        uri: Uri,
        output: File,
        onProgress: (Float) -> Unit = {},
    ): Result {
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()

        val extractor = MediaExtractor()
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

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val writer = WavWriter(output, TARGET_RATE)
            var resampler = if (sampleRate == TARGET_RATE) null else LinearResampler(sampleRate, TARGET_RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = -1

            while (!outputDone) {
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
                        val buffer = codec.getOutputBuffer(outIndex)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val mono = decodeToMono(buffer, channelCount, pcmEncoding)
                            val resampled = resampler?.process(mono) ?: mono
                            if (resampled.isNotEmpty()) writer.write(resampled)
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
            writer.close()
            onProgress(1f)

            val actualDuration = if (durationUs > 0) durationUs / 1000 else 0L
            return Result(output, actualDuration)
        } finally {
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
