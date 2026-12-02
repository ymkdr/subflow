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
        val id = uri.lastPathSegment?.toLongOrNull() ?: return emptyList()
        val audioOnly = uri.pathSegments.contains("audio")
        val base = if (audioOnly) {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        // Query the target first. On Android 10+ the folder can then be queried
        // directly; scanning the whole library here made opening a video wait
        // seconds before the first frame on big libraries.
        val target = queryKind(
            context,
            base,
            audioOnly,
            selection = MediaStore.MediaColumns._ID + " = ?",
            selectionArgs = arrayOf(id.toString()),
        ).firstOrNull() ?: return emptyList()

        if (Build.VERSION.SDK_INT >= 29 && target.folder.isNotBlank()) {
            val sameFolder = queryKind(
                context,
                base,
                audioOnly,
                selection = MediaStore.MediaColumns.RELATIVE_PATH + " = ?",
                selectionArgs = arrayOf(target.folder.trimEnd('/') + "/"),
            )
            if (sameFolder.isNotEmpty()) {
                return seriesSorted(
                    sameFolder.distinctBy { it.uri },
                    target.name,
                )
            }
        }
        // Older devices only expose a basename as "folder"; fall back to the
        // full scan there rather than returning a wrong folder.
        val all = query(context)
        return seriesSorted(
            all.filter { it.folder == target.folder && it.audioOnly == target.audioOnly },
            target.name,
        )
    }

    /**
     * Keep the queue to one series when the file names make that obvious
     * (第01集 / EP01 / S01E01 / 01.mp4), otherwise keep the whole folder.
     * Episode numbers drive the order, so 第10集 comes after 第9集.
     */
    private fun seriesSorted(files: List<LocalMedia>, targetName: String): List<LocalMedia> {
        val targetKey = seriesKey(targetName)
        val grouped = if (targetKey != null) {
            files.filter { seriesKey(it.name) == targetKey }
        } else {
            emptyList()
        }
        val chosen = if (grouped.size >= 2) grouped else files
        return chosen.sortedWith(
            compareBy<LocalMedia> { episodeNumber(it.name) }
                .thenBy { it.name.lowercase(java.util.Locale.getDefault()) },
        )
    }

    private fun seriesKey(name: String): String? {
        val base = name.substringBeforeLast('.').lowercase().trim()
        val episode = Regex(
            """(s\d{1,2}e\d{1,3}|ep?\s*\d{1,3}|第\s*\d{1,3}\s*[集话話]|\b\d{1,3}\b)""",
        )
        if (!episode.containsMatchIn(base)) return null
        val stripped = base
            .replace(episode, " ")
            .replace(Regex("""[\s._\-\[\]()（）]+"""), " ")
            .trim()
        return stripped.takeIf { it.length >= 2 }
    }

    private fun episodeNumber(name: String): Int {
        val base = name.substringBeforeLast('.')
        return Regex("""\d{1,4}""").findAll(base)
            .lastOrNull()?.value?.toIntOrNull() ?: Int.MAX_VALUE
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

    private fun queryKind(
        context: Context,
        collection: Uri,
        audioOnly: Boolean,
        selection: String? = null,
        selectionArgs: Array<String>? = null,
    ): List<LocalMedia> {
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
                selection,
                selectionArgs,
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