package com.subflow.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Checkpoint of one generation run, so a killed process can continue instead
 * of starting over.
 *
 * Only one run is tracked at a time: the app generates one video per screen.
 */
data class GenerationCheckpoint(
    val uri: String,
    val videoName: String,
    val audioOnly: Boolean,
    val language: String,
    val wavPath: String,
    val doneChunks: Int,
    val totalChunks: Int,
    val segments: List<AsrSegment>,
    val updatedAt: Long,
)

object GenerationStore {

    private const val FILE_NAME = "generation_state.json"

    fun load(context: Context): GenerationCheckpoint? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.isFile) return null
        return decode(runCatching { file.readText() }.getOrNull())
    }

    /** Pure decode, so the format can be unit-tested without Android. */
    fun decode(raw: String?): GenerationCheckpoint? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val segments = mutableListOf<AsrSegment>()
            val array = root.optJSONArray("segments")
            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    segments += AsrSegment(
                        startMs = item.getLong("start"),
                        endMs = item.getLong("end"),
                        text = item.getString("text"),
                        lang = item.optString("lang").takeIf { it.isNotBlank() }?.let(AsrLanguage::valueOf),
                    )
                }
            }
            GenerationCheckpoint(
                uri = root.getString("uri"),
                videoName = root.optString("name"),
                audioOnly = root.optBoolean("audioOnly", false),
                language = root.optString("language", AsrLanguage.AUTO.name),
                wavPath = root.optString("wav"),
                doneChunks = root.optInt("doneChunks", 0),
                totalChunks = root.optInt("totalChunks", 0),
                segments = segments,
                updatedAt = root.optLong("updatedAt"),
            )
        }.getOrNull()
    }

    fun save(context: Context, checkpoint: GenerationCheckpoint) {
        runCatching {
            File(context.filesDir, FILE_NAME).writeText(encode(checkpoint))
        }
    }

    /** Pure encode, so the format can be unit-tested without Android. */
    fun encode(checkpoint: GenerationCheckpoint): String {
        val array = JSONArray()
        checkpoint.segments.forEach { segment ->
            array.put(
                JSONObject()
                    .put("start", segment.startMs)
                    .put("end", segment.endMs)
                    .put("text", segment.text)
                    .put("lang", segment.lang?.name.orEmpty()),
            )
        }
        val root = JSONObject()
            .put("uri", checkpoint.uri)
            .put("name", checkpoint.videoName)
            .put("audioOnly", checkpoint.audioOnly)
            .put("language", checkpoint.language)
            .put("wav", checkpoint.wavPath)
            .put("doneChunks", checkpoint.doneChunks)
            .put("totalChunks", checkpoint.totalChunks)
            .put("segments", array)
            .put("updatedAt", checkpoint.updatedAt)
        return root.toString()
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }

    /** Stable cache name per video, so two videos never share a WAV. */
    fun wavFile(context: Context, uri: String): File {
        val digest = java.security.MessageDigest.getInstance("MD5")
            .digest(uri.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "asr_$digest.wav")
    }
}
