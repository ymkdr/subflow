package com.subflow.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * One resumable generation. Up to [GenerationStore.MAX_CHECKPOINTS] are kept.
 *
 * [sizeBytes]/[lastModified] identify the file, not just its URI: a replaced
 * file at the same path must not be resumed as if nothing changed.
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
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    /** VAD mode used for this run; a checkpoint from another mode must not resume. */
    val vadMode: String = VadMode.ENERGY.name,
)

object GenerationStore {

    const val MAX_CHECKPOINTS = 3

    private const val DIR = "checkpoints"

    private fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    private fun key(uri: String, language: String): String {
        val digest = java.security.MessageDigest.getInstance("MD5")
            .digest((uri + "|" + language).toByteArray())
            .joinToString("") { "%02x".format(it) }
        return digest
    }

    private fun fileFor(context: Context, uri: String, language: String): File =
        File(dir(context), key(uri, language) + ".json")

    fun load(context: Context, uri: String, language: AsrLanguage): GenerationCheckpoint? {
        val file = fileFor(context, uri, language.name)
        if (!file.isFile) return null
        return decode(runCatching { file.readText() }.getOrNull())
    }

    fun list(context: Context): List<GenerationCheckpoint> {
        val files = dir(context).listFiles { f -> f.isFile && f.name.endsWith(".json") }.orEmpty()
        return files.mapNotNull { file -> decode(runCatching { file.readText() }.getOrNull()) }
            .sortedByDescending { it.updatedAt }
    }

    fun save(context: Context, checkpoint: GenerationCheckpoint) {
        runCatching {
            val target = fileFor(context, checkpoint.uri, checkpoint.language)
            val temp = File(target.parentFile, target.name + ".tmp")
            temp.writeText(encode(checkpoint))
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            prune(context)
        }
    }

    fun clear(context: Context, uri: String, language: AsrLanguage) {
        val file = fileFor(context, uri, language.name)
        val checkpoint = decode(runCatching { file.readText() }.getOrNull())
        runCatching { file.delete() }
        checkpoint?.let { runCatching { File(it.wavPath).delete() } }
    }

    /** Drops the oldest checkpoints beyond [MAX_CHECKPOINTS] and their WAVs. */
    fun prune(context: Context, keep: Int = MAX_CHECKPOINTS) {
        val all = list(context)
        all.drop(keep).forEach { stale ->
            runCatching { fileFor(context, stale.uri, stale.language).delete() }
            runCatching { File(stale.wavPath).delete() }
        }
        cleanupOrphans(context)
    }

    /** Deletes cached WAVs that no checkpoint references any more. */
    fun cleanupOrphans(context: Context) {
        val referenced = list(context).map { File(it.wavPath).name }.toSet()
        context.cacheDir.listFiles { f -> f.name.startsWith("asr_") && f.name.endsWith(".wav") }
            .orEmpty()
            .filterNot { it.name in referenced }
            .forEach { runCatching { it.delete() } }
    }

    /** Stable cache name per video, so two videos never share a WAV. */
    fun wavFile(context: Context, uri: String): File {
        val digest = java.security.MessageDigest.getInstance("MD5")
            .digest(uri.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "asr_$digest.wav")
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
                sizeBytes = root.optLong("sizeBytes", 0L),
                lastModified = root.optLong("lastModified", 0L),
                vadMode = root.optString("vadMode", VadMode.ENERGY.name),
            )
        }.getOrNull()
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
        return JSONObject()
            .put("uri", checkpoint.uri)
            .put("name", checkpoint.videoName)
            .put("audioOnly", checkpoint.audioOnly)
            .put("language", checkpoint.language)
            .put("wav", checkpoint.wavPath)
            .put("doneChunks", checkpoint.doneChunks)
            .put("totalChunks", checkpoint.totalChunks)
            .put("segments", array)
            .put("updatedAt", checkpoint.updatedAt)
            .put("sizeBytes", checkpoint.sizeBytes)
            .put("lastModified", checkpoint.lastModified)
            .put("vadMode", checkpoint.vadMode)
            .toString()
    }
}
