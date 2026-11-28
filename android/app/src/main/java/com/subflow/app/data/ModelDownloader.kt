package com.subflow.app.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads model files one by one, first working source wins.
 *
 * Why this is stricter than the 0.2.1 downloader:
 * - a truncated model still looked like a file, and onnxruntime then aborted
 *   the whole process (SIGABRT) instead of throwing, so the app just vanished;
 * - the old code also never compared the received byte count to Content-Length.
 *
 * Downloads resume from a `.part` file, verify the byte count, and verify the
 * exact published size before a file is moved into place.
 */
object ModelDownloader {

    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val BUFFER_BYTES = 128 * 1024
    private const val USER_AGENT = "SubFlow/0.3"

    fun install(
        context: Context,
        spec: ModelSpec = ModelCatalog.default,
        onProgress: (Float) -> Unit = {},
    ) {
        installInto(ModelManager.modelDir(context, spec), spec, onProgress)
    }

    /** Testable core: downloads into [dir] without touching Android APIs. */
    fun installInto(
        dir: File,
        spec: ModelSpec,
        onProgress: (Float) -> Unit = {},
    ) {
        dir.mkdirs()
        val total = spec.requiredFiles.size.coerceAtLeast(1)
        var lastError: Throwable? = null

        for ((index, file) in spec.requiredFiles.withIndex()) {
            val target = File(dir, file.name)
            if (target.isFile && file.acceptsSize(target.length())) {
                onProgress((index + 1f) / total * 0.95f)
                continue
            }
            target.delete()
            val urls = spec.sources[file.name].orEmpty()
            if (urls.isEmpty()) {
                throw AsrUnavailableException("模型文件 " + file.name + " 没有下载地址。")
            }

            var done = false
            for (url in urls) {
                try {
                    downloadWithResume(url, target) { p ->
                        onProgress((index + p) / total * 0.95f)
                    }
                    if (!file.acceptsSize(target.length())) {
                        val actual = target.length()
                        target.delete()
                        File(dir, file.name + ".part").delete()
                        error("文件大小不符：实际 " + actual + " 字节，应为 " + expectedLabel(file))
                    }
                    done = true
                    break
                } catch (t: Throwable) {
                    lastError = t
                    target.delete()
                }
            }
            if (!done) {
                throw IllegalStateException(
                    "下载 " + file.name + " 失败：" + (lastError?.message ?: "网络错误") +
                        "。可以换个网络重试，或改用离线版安装包。",
                    lastError,
                )
            }
        }
        onProgress(1f)
    }

    private fun expectedLabel(file: ModelFile): String =
        if (file.expectedBytes > 0L) file.expectedBytes.toString() else "≥" + file.minBytes

    private fun downloadWithResume(url: String, target: File, onProgress: (Float) -> Unit) {
        val part = File(target.parentFile, target.name + ".part")
        var existing = if (part.isFile) part.length() else 0L

        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            if (existing > 0L) setRequestProperty("Range", "bytes=" + existing + "-")
        }
        try {
            val code = connection.responseCode
            val append: Boolean = when (code) {
                HttpURLConnection.HTTP_PARTIAL -> true
                HttpURLConnection.HTTP_OK -> {
                    existing = 0L
                    false
                }
                else -> error("HTTP " + code)
            }

            val contentLength = connection.contentLengthLong
            val expectedTotal = if (contentLength >= 0L) existing + contentLength else -1L

            connection.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var copied = existing
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (expectedTotal > 0L) {
                            onProgress((copied.toFloat() / expectedTotal).coerceIn(0f, 1f))
                        }
                    }
                }
            }

            if (expectedTotal > 0L && part.length() != expectedTotal) {
                error("连接中断：收到 " + part.length() + " / " + expectedTotal + " 字节")
            }
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            onProgress(1f)
        } finally {
            connection.disconnect()
        }
    }
}
