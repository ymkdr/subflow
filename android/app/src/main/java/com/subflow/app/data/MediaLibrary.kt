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
    /** Display folder, e.g. "Movies/Anime" or "Camera"; empty when unknown. */
    val folder: String = "",
)

/** A picture on the device, used for the custom backdrop picker. */
data class LocalImage(
    val uri: Uri,
    val name: String,
    val dateAddedSec: Long,
    val folder: String = "",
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

    /** Pictures are only needed for the custom-backdrop picker. */
    fun requiredImagePermissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasImagePermission(context: Context): Boolean =
        requiredImagePermissions().all {
            context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        }

    /** Files in the same folder as [uri], sorted by name; used for prev/next. */
    fun siblings(context: Context, uri: Uri): List<LocalMedia> {
        val all = query(context)
        val target = all.firstOrNull { it.uri == uri } ?: return emptyList()
        return all.filter { it.folder == target.folder && it.audioOnly == target.audioOnly }
            .sortedBy { it.name.lowercase(java.util.Locale.getDefault()) }
    }

    fun queryImages(context: Context): List<LocalImage> {
        val out = mutableListOf<LocalImage>()
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
        )
        if (Build.VERSION.SDK_INT >= 29) projection += MediaStore.MediaColumns.RELATIVE_PATH
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection.toTypedArray(),
                null,
                null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC",
            )?.use { cursor ->
                val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val added = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val path = if (Build.VERSION.SDK_INT >= 29) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    -1
                }
                while (cursor.moveToNext()) {
                    out += LocalImage(
                        uri = Uri.withAppendedPath(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            cursor.getLong(id).toString(),
                        ),
                        name = cursor.getString(name) ?: continue,
                        dateAddedSec = cursor.getLong(added),
                        folder = if (path >= 0) {
                            cursor.getString(path).orEmpty().trimEnd('/')
                        } else {
                            ""
                        },
                    )
                }
            }
        }
        return out
    }

    fun query(context: Context): List<LocalMedia> {
        val result = mutableListOf<LocalMedia>()
        result += queryKind(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, audioOnly = false)
        result += queryKind(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audioOnly = true)
        return result.sortedByDescending { it.dateAddedSec }
    }

    private fun queryKind(context: Context, collection: Uri, audioOnly: Boolean): List<LocalMedia> {
        val projectionList = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            if (audioOnly) MediaStore.Audio.Media.DURATION else MediaStore.Video.Media.DURATION,
        )
        if (Build.VERSION.SDK_INT >= 29) {
            projectionList += MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            projectionList += MediaStore.MediaColumns.DATA
        }
        val projection = projectionList.toTypedArray()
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
                val folderColumn = if (Build.VERSION.SDK_INT >= 29) {
                    cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                } else {
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                }
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: continue
                    val base = if (audioOnly) {
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    }
                    val rawFolder = if (folderColumn >= 0) cursor.getString(folderColumn) else null
                    val folder = when {
                        rawFolder.isNullOrBlank() -> ""
                        Build.VERSION.SDK_INT >= 29 -> rawFolder.trimEnd('/')
                        else -> rawFolder.substringBeforeLast('/', "").substringAfterLast('/')
                    }
                    out += LocalMedia(
                        uri = Uri.withAppendedPath(base, id.toString()),
                        name = name,
                        durationMs = cursor.getLong(durationColumn),
                        sizeBytes = cursor.getLong(sizeColumn),
                        dateAddedSec = cursor.getLong(dateColumn),
                        audioOnly = audioOnly,
                        folder = folder,
                    )
                }
            }
        }
        return out
    }
}