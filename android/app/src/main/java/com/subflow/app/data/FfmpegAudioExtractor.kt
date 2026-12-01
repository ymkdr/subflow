package com.subflow.app.data

import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * SF-502b: FFmpeg-based audio extraction.
 *
 * MediaCodec needs one binder hand-off per decoded frame; on PKC110 that is
 * ~76% of extraction time (queueInputBuffer/releaseOutputBuffer/advance).
 * FFmpeg decodes and resamples in-process and is ~44x faster on the same file.
 *
 * The caller (AudioExtractor) keeps MediaCodec as a fallback when this fails.
 */
internal object FfmpegAudioExtractor {

    private const val TAG = "FfmpegAudioExtractor"
    private const val STALL_TIMEOUT_MS = 30_000L

    fun extract(
        context: Context,
        uri: Uri,
        output: File,
        onProgress: (Float) -> Unit,
        shouldStop: () -> Boolean,
    ): Long {
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()
        val durationMs = probeDurationMs(context, uri)

        val pfd = openInput(context, uri)
        try {
            val inputPath = when {
                pfd != null -> "/proc/self/fd/" + pfd.fd
                uri.scheme == "file" -> uri.path ?: error("无法读取文件路径")
                else -> error("无法打开这个文件")
            }
            runFfmpeg(inputPath, output, durationMs, onProgress, shouldStop)
            return if (durationMs > 0) durationMs else durationFromWav(output)
        } finally {
            pfd?.close()
        }
    }

    /** Probe duration without decoding; MediaExtractor only reads metadata. */
    private fun probeDurationMs(context: Context, uri: Uri): Long {
        val extractor = MediaExtractor()
        return try {
            val afd = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r") }.getOrNull()
            if (afd != null) {
                afd.use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            } else {
                extractor.setDataSource(context, uri, null)
            }
            var duration = 0L
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                if (format.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                    duration = format.getLong(android.media.MediaFormat.KEY_DURATION) / 1000
                }
                break
            }
            duration
        } catch (t: Throwable) {
            Log.w(TAG, "duration probe failed", t)
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun runFfmpeg(
        inputPath: String,
        output: File,
        durationMs: Long,
        onProgress: (Float) -> Unit,
        shouldStop: () -> Boolean,
    ) {
        val command = FfmpegCommand.build(inputPath, output.absolutePath)
        val finished = CountDownLatch(1)
        val lastActivity = AtomicLong(SystemClock.elapsedRealtime())
        val completed = arrayOfNulls<FFmpegSession>(1)
        val session = FFmpegKit.executeAsync(
            command,
            { result ->
                completed[0] = result
                finished.countDown()
            },
            null,
            { statistics ->
                lastActivity.set(SystemClock.elapsedRealtime())
                if (durationMs > 0) {
                    val fraction = (statistics.time / durationMs.toDouble()).toFloat()
                    onProgress(fraction.coerceIn(0f, 1f))
                }
            },
        )

        while (!finished.await(200, TimeUnit.MILLISECONDS)) {
            if (shouldStop()) {
                FFmpegKit.cancel(session.sessionId)
                finished.await(5, TimeUnit.SECONDS)
                throw CancellationException("已取消")
            }
            if (SystemClock.elapsedRealtime() - lastActivity.get() > STALL_TIMEOUT_MS) {
                FFmpegKit.cancel(session.sessionId)
                finished.await(5, TimeUnit.SECONDS)
                throw IllegalStateException("音轨解码卡住：30 秒没有输出。这个视频的音频编码可能不受支持。")
            }
        }

        val result = completed[0] ?: session
        if (!ReturnCode.isSuccess(result.returnCode) || !output.isFile || output.length() <= 44) {
            val detail = result.failStackTrace ?: result.output ?: "unknown"
            throw IllegalStateException("FFmpeg 提取失败：" + detail.take(300))
        }
        onProgress(1f)
        Log.i(
            TAG,
            "stage=extract engine=ffmpeg durationMs=" + durationMs +
                " bytes=" + output.length(),
        )
    }

    private fun openInput(context: Context, uri: Uri): ParcelFileDescriptor? {
        if (uri.scheme == "file") return null
        return runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
    }

    private fun durationFromWav(file: File): Long =
        ((file.length() - 44).coerceAtLeast(0) * 1000L) / (16_000L * 2L)
}
