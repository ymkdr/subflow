package com.subflow.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A generated/edited subtitle project that survives app restarts. */
data class SavedSubtitleProject(
    val uri: String,
    val name: String,
    val cues: List<SubtitleCue>,
    val updatedAt: Long,
    /**
     * "video" for a real video project, "capture" for subtitles produced from
     * an SF-401 system-audio recording. Capture projects have no playable video
     * URI, so the home screen filters them out while the overlay screen lists
     * them (that is how a recording becomes a floating subtitle).
     */
    val kind: String = KIND_VIDEO,
) {
    companion object {
        const val KIND_VIDEO = "video"
        const val KIND_CAPTURE = "capture"
    }
}

/**
 * Minimal SF-302 persistence: one JSON project per video URI.
 *
 * This is not the full media library (fingerprint/playlists are Track B B48–B50);
 * it makes the current editor's output survive a process restart and gives the
 * home screen a "recent subtitles" entry.
 */
object SubtitleProjectStore {

    private const val DIR = "subtitle_projects"
    private const val MAX_PROJECTS = 20

    fun save(
        context: Context,
        uri: String,
        name: String,
        cues: List<SubtitleCue>,
        kind: String = SavedSubtitleProject.KIND_VIDEO,
    ) {
        if (cues.isEmpty()) return
        runCatching {
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val file = File(dir, key(uri) + ".json")
            file.writeText(encode(uri, name, cues, System.currentTimeMillis(), kind))
            prune(dir)
        }
    }

    fun load(context: Context, uri: String): SavedSubtitleProject? = runCatching {
        val file = File(File(context.filesDir, DIR), key(uri) + ".json")
        if (!file.isFile) return null
        decode(file.readText())
    }.getOrNull()

    fun list(context: Context): List<SavedSubtitleProject> = runCatching {
        val dir = File(context.filesDir, DIR)
        if (!dir.isDirectory) return emptyList()
        dir.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.mapNotNull { file -> runCatching { decode(file.readText()) }.getOrNull() }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
    }.getOrDefault(emptyList())

    fun delete(context: Context, uri: String) {
        runCatching { File(File(context.filesDir, DIR), key(uri) + ".json").delete() }
    }

    private fun prune(dir: File) {
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(".json") } ?: return
        if (files.size <= MAX_PROJECTS) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_PROJECTS).forEach { it.delete() }
    }

    private fun key(uri: String): String {
        val digest = java.security.MessageDigest.getInstance("MD5")
            .digest(uri.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun encode(
        uri: String,
        name: String,
        cues: List<SubtitleCue>,
        updatedAt: Long,
        kind: String = SavedSubtitleProject.KIND_VIDEO,
    ): String {
        val array = JSONArray()
        for (cue in cues) {
            array.put(
                JSONObject()
                    .put("startMs", cue.startMs)
                    .put("endMs", cue.endMs)
                    .put("text", cue.text)
                    .put("translation", cue.translation ?: JSONObject.NULL),
            )
        }
        return JSONObject()
            .put("uri", uri)
            .put("name", name)
            .put("updatedAt", updatedAt)
            .put("kind", kind)
            .put("cues", array)
            .toString()
    }

    internal fun decode(raw: String): SavedSubtitleProject {
        val root = JSONObject(raw)
        val array = root.getJSONArray("cues")
        val cues = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SubtitleCue(
                startMs = item.getLong("startMs"),
                endMs = item.getLong("endMs"),
                text = item.getString("text"),
                translation = if (item.isNull("translation")) null
                else item.getString("translation"),
            )
        }
        return SavedSubtitleProject(
            uri = root.getString("uri"),
            name = root.optString("name", "视频"),
            cues = cues,
            updatedAt = root.optLong("updatedAt", 0L),
            kind = root.optString("kind", SavedSubtitleProject.KIND_VIDEO),
        )
    }
}
