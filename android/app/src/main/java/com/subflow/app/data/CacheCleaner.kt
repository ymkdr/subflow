package com.subflow.app.data

import android.content.Context
import java.io.File

/**
 * Removes disposable app caches while keeping pending work and user data.
 *
 * cacheDir also contains system-audio recordings and the WAVs referenced by
 * resumable generation checkpoints. Those are work-in-progress, not cache, so
 * they stay. Everything in filesDir (projects, models, wallpapers, history)
 * is outside the cleanup scope entirely.
 */
object CacheCleaner {
    private const val CAPTURE_DIR = "captures"

    /** Top-level app cache roots. */
    private fun roots(context: Context): List<File> =
        listOf(context.cacheDir, context.externalCacheDir)
            .filterNotNull()
            .filter { it.isDirectory }
            .distinctBy { it.absolutePath }

    /** Files/dirs that must survive a cache cleanup. */
    private fun protectedPaths(context: Context): Set<String> = buildSet {
        add(File(context.cacheDir, CAPTURE_DIR).absolutePath)
        GenerationStore.list(context).forEach { add(File(it.wavPath).absolutePath) }
    }

    private fun isProtected(file: File, protected: Set<String>): Boolean {
        val path = file.absolutePath
        return protected.any { path == it || path.startsWith(it + File.separator) }
    }

    /** Bytes that [clear] is allowed to reclaim (pending work excluded). */
    fun cleanupBytes(context: Context): Long {
        val protected = protectedPaths(context)
        return roots(context).sumOf { root ->
            root.walkTopDown()
                .filter { it.isFile && !isProtected(it, protected) }
                .sumOf { it.length() }
        }
    }

    /** Deletes disposable cache files; returns the number of bytes freed. */
    fun clear(context: Context): Long {
        val before = cleanupBytes(context)
        val protected = protectedPaths(context)
        roots(context).forEach { root ->
            root.walkBottomUp()
                .filter { it != root && !isProtected(it, protected) }
                .forEach { runCatching { it.delete() } }
        }
        // Remove any 'asr_' WAV that no checkpoint references any more; the
        // WAVs that are still referenced were kept above.
        GenerationStore.cleanupOrphans(context)
        AudioCoverCache.clear()
        return (before - cleanupBytes(context)).coerceAtLeast(0L)
    }
}
