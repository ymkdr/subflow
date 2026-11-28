package com.subflow.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class LocalMedia(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val audioOnly: Boolean,
)

/**
 * Lists videos (and audio files) from MediaStore, so the app does not have to
 * rely on the vendor's document picker. On the Huawei test device the system
 * "Files" app crashes when SubFlow asks it for a file; MediaStore has no such
 * problem.
 */
object MediaLibrary {

    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasPermission(context: Context): Boolean =
        requiredPermissions().all {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    fun query(context: Context): List<LocalMedia> {
        val result = mutableListOf<LocalMedia>()
        result += queryKind(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, audioOnly = false)
        result += queryKind(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audioOnly = true)
        return result.sortedByDescending { it.dateAddedSec }
    }

    private fun queryKind(context: Context, collection: Uri, audioOnly: Boolean): List<LocalMedia> {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            if (audioOnly) MediaStore.Audio.Media.DURATION else MediaStore.Video.Media.DURATION,
        )
        val out = mutableListOf<LocalMedia>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC",
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val durationColumn = cursor.getColumnIndexOrThrow(
                    if (audioOnly) MediaStore.Audio.Media.DURATION else MediaStore.Video.Media.DURATION,
                )
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: continue
                    val base = if (audioOnly) {
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    }
                    out += LocalMedia(
                        uri = Uri.withAppendedPath(base, id.toString()),
                        name = name,
                        durationMs = cursor.getLong(durationColumn),
                        sizeBytes = cursor.getLong(sizeColumn),
                        dateAddedSec = cursor.getLong(dateColumn),
                        audioOnly = audioOnly,
                    )
                }
            }
        }
        return out
    }
}
