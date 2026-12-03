package com.subflow.app.data

import android.content.Context
import android.net.Uri
import java.security.MessageDigest

/**
 * B48 / ADR-016: identify a video by its content, not by its URI.
 *
 * size + head hash + tail hash is enough to survive rename/move/unzip and to
 * refuse a re-encoded file (which should not silently inherit old subtitles).
 * Duration is added when the media store already knows it, but a missing
 * duration does not block matching.
 */
object MediaFingerprint {

    private const val CHUNK = 2 * 1024 * 1024

    fun compute(context: Context, uri: Uri): String? = runCatching {
        val resolver = context.contentResolver
        val pfd = resolver.openFileDescriptor(uri, "r") ?: return null
        pfd.use { descriptor ->
            val size = descriptor.statSize
            if (size <= 0) return null
            val digest = MessageDigest.getInstance("MD5")
            java.io.FileInputStream(descriptor.fileDescriptor).use { input ->
                val head = ByteArray(minOf(CHUNK.toLong(), size).toInt())
                var read = 0
                while (read < head.size) {
                    val n = input.read(head, read, head.size - read)
                    if (n <= 0) break
                    read += n
                }
                digest.update(head, 0, read)
                val tailStart = (size - CHUNK).coerceAtLeast(0L)
                input.channel.position(tailStart)
                val tail = ByteArray(minOf(CHUNK.toLong(), size - tailStart).toInt())
                var tailRead = 0
                while (tailRead < tail.size) {
                    val n = input.read(tail, tailRead, tail.size - tailRead)
                    if (n <= 0) break
                    tailRead += n
                }
                digest.update(tail, 0, tailRead)
                digest.update(("|" + size + "|").toByteArray())
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }.getOrNull()
}
