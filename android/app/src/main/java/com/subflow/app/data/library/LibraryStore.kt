package com.subflow.app.data.library

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A video/audio file the user opened at least once. */
data class LibraryVideo(
    val uri: String,
    val name: String,
    val lastOpenedAt: Long,
    val positionMs: Long = 0L,
    val hasProject: Boolean = false,
)

/** A playlist: automatic (folder/series inference, batch 3) or manual. */
data class LibraryPlaylist(
    val id: String,
    val name: String,
    val auto: Boolean,
    val uris: List<String> = emptyList(),
)

/** Pinned item that survives LRU cleanup. */
data class LibraryFavorite(
    val uri: String,
    val name: String,
    val addedAt: Long,
)

data class LibraryData(
    val history: List<LibraryVideo> = emptyList(),
    val playlists: List<LibraryPlaylist> = emptyList(),
    val favorites: List<LibraryFavorite> = emptyList(),
)

/**
 * Minimal library contract for batch 1 (SF-B48 data seam).
 *
 * Only metadata is stored here - no video bytes. Fingerprinting, series
 * inference and LRU cleanup arrive in batch 3; this file is the seam those
 * features plug into, so the UI can be built first.
 */
class LibraryStore(context: Context) {

    private val file = File(context.filesDir, "library.json")

    fun load(): LibraryData {
        if (!file.exists()) return LibraryData()
        return runCatching {
            val root = JSONObject(file.readText())
            LibraryData(
                history = root.optJSONArray("history").toVideos(),
                playlists = root.optJSONArray("playlists").toPlaylists(),
                favorites = root.optJSONArray("favorites").toFavorites(),
            )
        }.getOrDefault(LibraryData())
    }

    /** Remember that a file was opened; newest first, capped at 200 entries. */
    fun recordOpen(uri: String, name: String, positionMs: Long = 0L): LibraryData {
        val data = load()
        val previous = data.history.firstOrNull { it.uri == uri }
        val keptPosition = if (positionMs <= 0L) previous?.positionMs ?: 0L else positionMs
        val updated = listOf(
            LibraryVideo(
                uri = uri,
                name = name,
                lastOpenedAt = System.currentTimeMillis(),
                positionMs = keptPosition,
            ),
        ) + data.history.filterNot { it.uri == uri }
        return data.copy(history = updated.take(MAX_HISTORY)).also(::persist)
    }

    /** Keep the resume point in sync without reordering the history list. */
    fun updateHistoryPosition(uri: String, positionMs: Long): LibraryData {
        val data = load()
        if (data.history.none { it.uri == uri }) return data
        val updated = data.history.map {
            if (it.uri == uri) it.copy(positionMs = positionMs.coerceAtLeast(0L)) else it
        }
        return data.copy(history = updated).also(::persist)
    }

    fun toggleFavorite(uri: String, name: String): LibraryData {
        val data = load()
        val existing = data.favorites.firstOrNull { it.uri == uri }
        val favorites = if (existing != null) {
            data.favorites.filterNot { it.uri == uri }
        } else {
            listOf(LibraryFavorite(uri, name, System.currentTimeMillis())) + data.favorites
        }
        return data.copy(favorites = favorites).also(::persist)
    }

    fun createPlaylist(name: String): LibraryData {
        val data = load()
        val playlist = LibraryPlaylist(
            id = "manual-" + System.currentTimeMillis(),
            name = name,
            auto = false,
        )
        return data.copy(playlists = data.playlists + playlist).also(::persist)
    }

    fun addToPlaylist(playlistId: String, uri: String): LibraryData {
        val data = load()
        val playlists = data.playlists.map { playlist ->
            if (playlist.id == playlistId) {
                playlist.copy(uris = (playlist.uris + uri).distinct())
            } else {
                playlist
            }
        }
        return data.copy(playlists = playlists).also(::persist)
    }

    fun removeFromPlaylist(playlistId: String, uri: String): LibraryData {
        val data = load()
        val playlists = data.playlists.map { playlist ->
            if (playlist.id == playlistId) {
                playlist.copy(uris = playlist.uris.filterNot { it == uri })
            } else {
                playlist
            }
        }
        return data.copy(playlists = playlists).also(::persist)
    }

    fun renamePlaylist(playlistId: String, name: String): LibraryData {
        val data = load()
        val playlists = data.playlists.map { playlist ->
            if (playlist.id == playlistId) playlist.copy(name = name) else playlist
        }
        return data.copy(playlists = playlists).also(::persist)
    }

    fun deletePlaylist(playlistId: String): LibraryData {
        val data = load()
        return data.copy(
            playlists = data.playlists.filterNot { it.id == playlistId },
        ).also(::persist)
    }

    fun movePlaylistItem(playlistId: String, from: Int, to: Int): LibraryData {
        val data = load()
        val playlists = data.playlists.map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            val items = playlist.uris.toMutableList()
            if (from !in items.indices || to !in items.indices || from == to) {
                return@map playlist
            }
            val item = items.removeAt(from)
            items.add(to, item)
            playlist.copy(uris = items)
        }
        return data.copy(playlists = playlists).also(::persist)
    }

    fun clearHistory(): LibraryData = load().copy(history = emptyList()).also(::persist)

    private fun persist(data: LibraryData) {
        runCatching {
            val root = JSONObject()
            root.put("history", JSONArray().apply {
                data.history.forEach {
                    put(JSONObject().put("uri", it.uri).put("name", it.name)
                        .put("lastOpenedAt", it.lastOpenedAt).put("positionMs", it.positionMs)
                        .put("hasProject", it.hasProject))
                }
            })
            root.put("playlists", JSONArray().apply {
                data.playlists.forEach {
                    put(JSONObject().put("id", it.id).put("name", it.name).put("auto", it.auto)
                        .put("uris", JSONArray(it.uris)))
                }
            })
            root.put("favorites", JSONArray().apply {
                data.favorites.forEach {
                    put(JSONObject().put("uri", it.uri).put("name", it.name).put("addedAt", it.addedAt))
                }
            })
            file.writeText(root.toString())
        }
    }

    private fun JSONArray?.toVideos(): List<LibraryVideo> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            LibraryVideo(
                uri = o.optString("uri"),
                name = o.optString("name"),
                lastOpenedAt = o.optLong("lastOpenedAt"),
                positionMs = o.optLong("positionMs"),
                hasProject = o.optBoolean("hasProject"),
            )
        }
    }

    private fun JSONArray?.toPlaylists(): List<LibraryPlaylist> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            LibraryPlaylist(
                id = o.optString("id"),
                name = o.optString("name"),
                auto = o.optBoolean("auto"),
                uris = o.optJSONArray("uris").toStringList(),
            )
        }
    }

    private fun JSONArray?.toFavorites(): List<LibraryFavorite> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            val o = optJSONObject(i) ?: return@mapNotNull null
            LibraryFavorite(
                uri = o.optString("uri"),
                name = o.optString("name"),
                addedAt = o.optLong("addedAt"),
            )
        }
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }
    }

    private companion object {
        const val MAX_HISTORY = 200
    }
}
