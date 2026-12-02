package com.subflow.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class VideoBookmark(val positionMs: Long, val label: String = "")

/** Per-video bookmarks, stored as a small JSON array in SharedPreferences. */
class BookmarkStore(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_bookmarks", Context.MODE_PRIVATE)

    fun list(uri: String): List<VideoBookmark> {
        val raw = prefs.getString(key(uri), null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        VideoBookmark(
                            positionMs = item.optLong("position", 0L),
                            label = item.optString("label", ""),
                        ),
                    )
                }
            }.sortedBy { it.positionMs }
        }.getOrDefault(emptyList())
    }

    fun add(uri: String, positionMs: Long, label: String = "") {
        if (positionMs <= 0L) return
        val items = list(uri).filterNot { kotlin.math.abs(it.positionMs - positionMs) < 1_000L } +
            VideoBookmark(positionMs, label)
        save(uri, items)
    }

    fun remove(uri: String, positionMs: Long) {
        save(uri, list(uri).filterNot { it.positionMs == positionMs })
    }

    private fun save(uri: String, items: List<VideoBookmark>) {
        val array = JSONArray()
        items.sortedBy { it.positionMs }.forEach {
            array.put(JSONObject().put("position", it.positionMs).put("label", it.label))
        }
        prefs.edit().putString(key(uri), array.toString()).apply()
    }

    private fun key(uri: String): String = "bm_" + uri.hashCode()
}
