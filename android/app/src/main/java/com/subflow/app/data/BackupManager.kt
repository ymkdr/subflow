package com.subflow.app.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Local-only backup of the library, player preferences and subtitle projects.
 * Deliberately small: no videos and no models, so a backup stays tiny, but the
 * subtitle projects are included because reinstalling would otherwise lose work
 * that cannot be regenerated for free.
 */
object BackupManager {
    private const val ENTRY_LIBRARY = "library.json"
    private const val ENTRY_PLAYER = "shared_prefs/subflow_player.xml"
    private const val ENTRY_STATE = "shared_prefs/subflow_player_state.xml"
    private const val PROJECT_DIR = "subtitle_projects"
    private const val PROJECT_PREFIX = PROJECT_DIR + "/"

    fun export(context: Context, target: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(target)?.use { output ->
            ZipOutputStream(output).use { zip ->
                addFile(zip, ENTRY_LIBRARY, File(context.filesDir, "library.json"))
                // Every preference file: theme, recognition language, translation
                // engine, background, sidecar folder… A restore that silently
                // resets them looks like a bug to the user.
                File(context.dataDir, "shared_prefs")
                    .listFiles { file -> file.isFile && file.name.endsWith(".xml") }
                    ?.forEach { pref ->
                        addFile(zip, "shared_prefs/" + pref.name, pref)
                    }
                File(context.filesDir, PROJECT_DIR)
                    .listFiles { file -> file.isFile && file.name.endsWith(".json") }
                    ?.forEach { project ->
                        addFile(zip, PROJECT_PREFIX + project.name, project)
                    }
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
                    val target = when {
                        name == ENTRY_LIBRARY -> File(context.filesDir, "library.json")
                        name.startsWith("shared_prefs/") && name.endsWith(".xml") &&
                            name.count { it == '/' } == 1 ->
                            File(context.dataDir, name)
                        name.startsWith(PROJECT_PREFIX) && name.endsWith(".json") &&
                            !name.contains("..") ->
                            File(File(context.filesDir, PROJECT_DIR), name.removePrefix(PROJECT_PREFIX))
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
