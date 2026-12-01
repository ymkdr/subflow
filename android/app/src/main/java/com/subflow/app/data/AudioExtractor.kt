package com.subflow.app.data

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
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
    private const val TAG = "AudioExtractor"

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
        val extractStarted = System.nanoTime()

        // SF-502b: FFmpeg is ~44x faster than MediaCodec on PKC110 (MediaCodec
        // spends ~76% of the time in per-frame binder hand-offs). Keep
        // MediaCodec as the fallback for anything FFmpeg cannot open.
        val ffmpegStarted = System.nanoTime()
        try {
            val durationMs = FfmpegAudioExtractor.extract(
                context, uri, output, onProgress, shouldStop,
            )
            Log.i(
                TAG,
                "stage=extract engine=ffmpeg totalMs=" + (System.nanoTime() - ffmpegStarted) / 1_000_000 +
                    " durationMs=" + durationMs + " bytes=" + output.length(),
            )
            return Result(output, durationMs)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            Log.w(TAG, "ffmpeg extraction failed; falling back to MediaCodec", t)
            runCatching { output.delete() }
        }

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
            val initStarted = System.nanoTime()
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
            val initNanos = System.nanoTime() - initStarted

            val wavWriter = WavWriter(output, TARGET_RATE)
            writer = wavWriter
            var resampler = if (sampleRate == TARGET_RATE) null else LinearResampler(sampleRate, TARGET_RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastProgress = -1
            var lastActivity = System.currentTimeMillis()
            // SF-502a: where does extraction time actually go? These counters
            // are cheap (a few nanoTime calls per buffer) and do not change
            // behaviour; the summary is logged once when the file is done.
            var inputWaitNanos = 0L
            var readNanos = 0L
            var outputWaitNanos = 0L
            var monoNanos = 0L
            var resampleNanos = 0L
            var writeNanos = 0L
            var getInputNanos = 0L
            var queueInputNanos = 0L
            var advanceNanos = 0L
            var getOutputNanos = 0L
            var releaseOutputNanos = 0L
            var outputBuffers = 0
            var outputFrames = 0L
            var inputQueued = 0
            val setupNanos = System.nanoTime() - extractStarted

            while (!outputDone) {
                if (shouldStop()) throw CancellationException("已取消")
                if (System.currentTimeMillis() - lastActivity > STALL_TIMEOUT_MS) {
                    throw IllegalStateException(
                        "音轨解码卡住：" + (STALL_TIMEOUT_MS / 1000) +
                            " 秒没有输出。这个视频的音频编码可能不受支持。",
                    )
                }
                if (!inputDone) {
                    val inputWaitStart = System.nanoTime()
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    inputWaitNanos += System.nanoTime() - inputWaitStart
                    if (inIndex >= 0) {
                        val getInputStart = System.nanoTime()
                        val input = codec.getInputBuffer(inIndex)
                        getInputNanos += System.nanoTime() - getInputStart
                        if (input == null) {
                            val queueStart = System.nanoTime()
                            codec.queueInputBuffer(inIndex, 0, 0, 0, 0)
                            queueInputNanos += System.nanoTime() - queueStart
                        } else {
                            val readStart = System.nanoTime()
                            val size = extractor.readSampleData(input, 0)
                            readNanos += System.nanoTime() - readStart
                            if (size < 0) {
                                val queueStart = System.nanoTime()
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                queueInputNanos += System.nanoTime() - queueStart
                                inputDone = true
                            } else {
                                val queueStart = System.nanoTime()
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                queueInputNanos += System.nanoTime() - queueStart
                                inputQueued++
                                val advanceStart = System.nanoTime()
                                extractor.advance()
                                advanceNanos += System.nanoTime() - advanceStart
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

                val outputWaitStart = System.nanoTime()
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                outputWaitNanos += System.nanoTime() - outputWaitStart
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
                        val getOutputStart = System.nanoTime()
                        val buffer = codec.getOutputBuffer(outIndex)
                        getOutputNanos += System.nanoTime() - getOutputStart
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val monoStart = System.nanoTime()
                            val mono = decodeToMono(buffer, channelCount, pcmEncoding)
                            monoNanos += System.nanoTime() - monoStart
                            val resampleStart = System.nanoTime()
                            val resampled = resampler?.process(mono) ?: mono
                            resampleNanos += System.nanoTime() - resampleStart
                            if (resampled.isNotEmpty()) {
                                val writeStart = System.nanoTime()
                                wavWriter.write(resampled)
                                writeNanos += System.nanoTime() - writeStart
                                outputFrames += resampled.size
                            }
                            outputBuffers++
                        }
                        val releaseStart = System.nanoTime()
                        codec.releaseOutputBuffer(outIndex, false)
                        releaseOutputNanos += System.nanoTime() - releaseStart
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val closeStarted = System.nanoTime()
            codec.stop()
            codec.release()
            decoder = null
            wavWriter.close()
            writer = null
            val closeNanos = System.nanoTime() - closeStarted
            onProgress(1f)

            val actualDuration = if (durationUs > 0) durationUs / 1000 else 0L
            Log.i(
                TAG,
                "stage=extract engine=mediacodec totalMs=" + (System.nanoTime() - extractStarted) / 1_000_000 +
                    " initMs=" + initNanos / 1_000_000 +
                    " inputWaitMs=" + inputWaitNanos / 1_000_000 +
                    " readMs=" + readNanos / 1_000_000 +
                    " outputWaitMs=" + outputWaitNanos / 1_000_000 +
                    " monoMs=" + monoNanos / 1_000_000 +
                    " resampleMs=" + resampleNanos / 1_000_000 +
                    " writeMs=" + writeNanos / 1_000_000 +
                    " getInputMs=" + getInputNanos / 1_000_000 +
                    " queueInputMs=" + queueInputNanos / 1_000_000 +
                    " advanceMs=" + advanceNanos / 1_000_000 +
                    " getOutputMs=" + getOutputNanos / 1_000_000 +
                    " releaseOutputMs=" + releaseOutputNanos / 1_000_000 +
                    " setupMs=" + setupNanos / 1_000_000 +
                    " closeMs=" + closeNanos / 1_000_000 +
                    " inputQueued=" + inputQueued +
                    " buffers=" + outputBuffers +
                    " outputFrames=" + outputFrames,
            )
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