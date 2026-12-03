package com.subflow.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.launch

/**
 * B48 "秒开": keep the last frame of each video so reopening shows something
 * instantly instead of a black screen while ExoPlayer builds its pipeline.
 *
 * Files live in cacheDir (no backup, cleaned by the system) and are capped to a
 * small number so a big library cannot grow without bound.
 */
object FrameCache {

    private const val DIR = "frames"
    private const val MAX_FILES = 24

    /**
     * Writes happen after the player screen is already gone, so they must not
     * use the screen's composition scope (that would cancel the write).
     */
    private val io = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
    )

    private fun key(uri: Uri): String {
        val digest = MessageDigest.getInstance("MD5").digest(uri.toString().toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun file(context: Context, uri: Uri): File =
        File(File(context.cacheDir, DIR).apply { mkdirs() }, key(uri) + ".jpg")

    fun load(context: Context, uri: Uri): Bitmap? = runCatching {
        val f = file(context, uri)
        if (!f.isFile) return null
        BitmapFactory.decodeFile(f.absolutePath)
    }.getOrNull()

    fun save(context: Context, uri: Uri, bitmap: Bitmap) {
        io.launch {
            runCatching {
                val f = file(context, uri)
                f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                trim(context)
            }
        }
    }

    private fun trim(context: Context) {
        val dir = File(context.cacheDir, DIR)
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }
}
