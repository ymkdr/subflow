package com.subflow.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache

/**
 * B53: cached audio artwork.
 *
 * Reading an embedded cover means opening the file with
 * MediaMetadataRetriever, which is slow enough to be visible when switching
 * between tracks. Keep a small in-memory LRU keyed by URI.
 */
object AudioCoverCache {

    private val cache = LruCache<String, Bitmap>(12)

    fun load(context: Context, uri: Uri): Bitmap? {
        val key = uri.toString()
        cache.get(key)?.let { return it }
        val bitmap = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val bytes = retriever.embeddedPicture
                if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull() ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    fun clear() {
        cache.evictAll()
    }
}
