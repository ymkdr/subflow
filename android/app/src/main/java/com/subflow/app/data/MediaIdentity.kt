package com.subflow.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/** Size + last-modified of a picked file, used to prove it is the same file. */
data class MediaIdentity(val sizeBytes: Long, val lastModified: Long)

object MediaIdentityReader {

    fun of(context: Context, uri: Uri): MediaIdentity {
        val projection = arrayOf(
            OpenableColumns.SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val fromDocuments = runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val modifiedIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                MediaIdentity(
                    sizeBytes = if (sizeIndex >= 0) cursor.getLong(sizeIndex) else 0L,
                    lastModified = if (modifiedIndex >= 0) cursor.getLong(modifiedIndex) else 0L,
                )
            }
        }.getOrNull()
        if (fromDocuments != null) return fromDocuments

        // MediaStore may not expose those columns; size alone still helps.
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use MediaIdentity(0L, 0L)
                val index = c.getColumnIndex(OpenableColumns.SIZE)
                MediaIdentity(if (index >= 0) c.getLong(index) else 0L, 0L)
            } ?: MediaIdentity(0L, 0L)
        }.getOrDefault(MediaIdentity(0L, 0L))
    }

    /** Unknown values (0) do not block a match; they simply cannot prove one. */
    fun matches(stored: MediaIdentity, current: MediaIdentity): Boolean {
        val sizeOk = stored.sizeBytes <= 0L || current.sizeBytes <= 0L ||
            stored.sizeBytes == current.sizeBytes
        val timeOk = stored.lastModified <= 0L || current.lastModified <= 0L ||
            stored.lastModified == current.lastModified
        return sizeOk && timeOk
    }
}
