package com.subflow.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * SF-B58 custom backdrop: a user image (static or animated) behind the app.
 *
 * [dark] is the measured tone of the image; the theme uses it to pick light or
 * dark text and the scrim strength, so text stays readable on any picture.
 */
data class BackdropState(
    val uri: String? = null,
    val blur: Float = 10f,
    val dark: Boolean = true,
) {
    val active: Boolean get() = uri != null
}

/** One saved wallpaper in the in-app gallery. */
data class BackdropEntry(
    val id: String,
    val name: String,
    val path: String,
    val dark: Boolean,
    val addedAt: Long,
)

object BackdropHub {
    val state = MutableStateFlow(BackdropState())
}

/**
 * Wallpapers live in filesDir/backdrops; the selection is small JSON in prefs.
 * Earlier builds kept a single file in filesDir/backdrop_custom, which is
 * migrated into the gallery on first read so existing users keep their image.
 */
class BackdropSettings(private val context: Context) {
    private val prefs = context.getSharedPreferences("subflow_backdrop", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "backdrops")

    fun entries(): List<BackdropEntry> {
        ensureMigrated()
        return loadEntries().filter { File(it.path).isFile }
    }

    fun state(): BackdropState {
        val list = entries()
        val activeId = prefs.getString(KEY_ACTIVE, null)
        val active = list.firstOrNull { it.id == activeId }
        return BackdropState(
            uri = active?.path ?: prefs.getString(KEY_URI, null),
            blur = prefs.getFloat(KEY_BLUR, 10f),
            dark = active?.dark ?: prefs.getBoolean(KEY_DARK, true),
        )
    }

    /** Copies the picked image into the app and makes it the active wallpaper. */
    fun import(uri: Uri, displayName: String): BackdropEntry? {
        ensureMigrated()
        val current = loadEntries()
        if (current.size >= MAX_ENTRIES) return null
        dir.mkdirs()

        val extension = extensionFor(uri, displayName)
        val id = "wall_" + System.currentTimeMillis()
        val file = File(dir, id + "." + extension)
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            } != null && file.length() > 0L
        }.getOrDefault(false)
        if (!copied) {
            file.delete()
            return null
        }

        val entry = BackdropEntry(
            id = id,
            name = displayName.ifBlank { "壁纸" },
            path = file.absolutePath,
            dark = ImageTone.isDark(context, Uri.fromFile(file)),
            addedAt = System.currentTimeMillis(),
        )
        saveEntries(current + entry)
        activate(entry)
        return entry
    }

    fun activate(entry: BackdropEntry) {
        prefs.edit()
            .putString(KEY_ACTIVE, entry.id)
            .putBoolean(KEY_DARK, entry.dark)
            .apply()
        BackdropHub.state.value = BackdropState(
            uri = entry.path,
            blur = prefs.getFloat(KEY_BLUR, 10f),
            dark = entry.dark,
        )
    }

    fun update(state: BackdropState) {
        prefs.edit()
            .putFloat(KEY_BLUR, state.blur)
            .putBoolean(KEY_DARK, state.dark)
            .apply()
        BackdropHub.state.value = state
    }

    /** Turns the backdrop off but keeps every saved wallpaper. */
    fun clear() {
        prefs.edit().remove(KEY_ACTIVE).remove(KEY_URI).apply()
        BackdropHub.state.value = BackdropState(blur = prefs.getFloat(KEY_BLUR, 10f))
    }

    fun remove(entry: BackdropEntry) {
        val remaining = loadEntries().filterNot { it.id == entry.id }
        saveEntries(remaining)
        File(entry.path).delete()
        if (prefs.getString(KEY_ACTIVE, null) == entry.id) {
            val next = remaining.firstOrNull()
            if (next != null) {
                activate(next)
            } else {
                clear()
            }
        }
    }

    private fun loadEntries(): List<BackdropEntry> = runCatching {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val o = array.optJSONObject(index) ?: return@mapNotNull null
            BackdropEntry(
                id = o.optString("id"),
                name = o.optString("name"),
                path = o.optString("path"),
                dark = o.optBoolean("dark", true),
                addedAt = o.optLong("addedAt"),
            )
        }
    }.getOrDefault(emptyList())

    private fun saveEntries(entries: List<BackdropEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("name", entry.name)
                    .put("path", entry.path)
                    .put("dark", entry.dark)
                    .put("addedAt", entry.addedAt),
            )
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    private fun ensureMigrated() {
        if (prefs.contains(KEY_ENTRIES)) return
        val legacy = prefs.getString(KEY_URI, null) ?: run {
            prefs.edit().putString(KEY_ENTRIES, "[]").apply()
            return
        }
        val path = runCatching { Uri.parse(legacy).path }.getOrNull()
        val file = path?.let { File(it) }
        if (file == null || !file.isFile) {
            prefs.edit().putString(KEY_ENTRIES, "[]").apply()
            return
        }
        val entry = BackdropEntry(
            id = "legacy",
            name = "我的壁纸",
            path = file.absolutePath,
            dark = prefs.getBoolean(KEY_DARK, true),
            addedAt = file.lastModified(),
        )
        saveEntries(listOf(entry))
        prefs.edit().putString(KEY_ACTIVE, entry.id).apply()
    }

    private fun extensionFor(uri: Uri, name: String): String {
        val fromName = name.substringAfterLast('.', "").lowercase()
        if (fromName in IMAGE_EXTENSIONS) return fromName
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return when {
            mime.contains("gif") -> "gif"
            mime.contains("webp") -> "webp"
            mime.contains("png") -> "png"
            mime.contains("bmp") -> "bmp"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            else -> "img"
        }
    }

    private companion object {
        const val KEY_URI = "uri"
        const val KEY_BLUR = "blur"
        const val KEY_DARK = "dark"
        const val KEY_ENTRIES = "entries"
        const val KEY_ACTIVE = "active_id"
        const val MAX_ENTRIES = 20
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
    }
}

/** Average luminance of the first frame; decides the text tone. */
object ImageTone {
    fun isDark(context: Context, uri: Uri): Boolean = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return true
        val smallest = minOf(bounds.outWidth, bounds.outHeight)
        val sample = Integer.highestOneBit(maxOf(1, smallest / 48)).coerceAtLeast(1)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return true
        var sum = 0.0
        var count = 0
        val stepX = maxOf(1, bitmap.width / 12)
        val stepY = maxOf(1, bitmap.height / 12)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val lum = 0.2126 * ((pixel shr 16) and 0xFF) +
                    0.7152 * ((pixel shr 8) and 0xFF) +
                    0.0722 * (pixel and 0xFF)
                sum += lum
                count++
                x += stepX
            }
            y += stepY
        }
        bitmap.recycle()
        count > 0 && (sum / count) < 140.0
    }.getOrDefault(true)
}
