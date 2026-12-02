package com.subflow.app.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Local-only backup of the library and player preferences. Deliberately small:
 * no videos, models or subtitle projects, so a backup stays a few KB.
 */
object BackupManager {
    private const val ENTRY_LIBRARY = "library.json"
    private const val ENTRY_PLAYER = "shared_prefs/subflow_player.xml"
    private const val ENTRY_STATE = "shared_prefs/subflow_player_state.xml"

    fun export(context: Context, target: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(target)?.use { output ->
            ZipOutputStream(output).use { zip ->
                addFile(zip, ENTRY_LIBRARY, File(context.filesDir, "library.json"))
                addFile(zip, ENTRY_PLAYER, File(context.dataDir, ENTRY_PLAYER))
                addFile(zip, ENTRY_STATE, File(context.dataDir, ENTRY_STATE))
            }
        } ?: error("无法写入备份")
        true
    }.getOrDefault(false)

    fun restore(context: Context, source: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(source)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entry: ZipEntry? = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    val target = when (name) {
                        ENTRY_LIBRARY -> File(context.filesDir, "library.json")
                        ENTRY_PLAYER -> File(context.dataDir, ENTRY_PLAYER)
                        ENTRY_STATE -> File(context.dataDir, ENTRY_STATE)
                        else -> null
                    }
                    if (target != null) {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { output -> zip.copyTo(output) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: error("无法读取备份")
        true
    }.getOrDefault(false)

    private fun addFile(zip: ZipOutputStream, name: String, file: File) {
        if (!file.exists()) return
        zip.putNextEntry(ZipEntry(name))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }
}
