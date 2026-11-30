package com.subflow.app.data

import android.content.Context
import java.io.File

/**
 * Locates model packages on disk and answers "is this model usable?".
 *
 * Every model lives in its own directory under files/models, so adding
 * SenseVoice/Whisper never disturbs an existing Paraformer install.
 */
object ModelManager {

    private const val MODELS_ROOT = "models"

    fun modelsRoot(context: Context): File {
        // Internal storage avoids FUSE/scoped-storage surprises when the
        // native sherpa runtime opens model files by absolute path.
        return File(context.filesDir, MODELS_ROOT)
    }

    fun modelDir(context: Context, spec: ModelSpec = ModelCatalog.default): File {
        return File(modelsRoot(context), spec.dirName)
    }

    /**
     * A model counts as installed only when every required file exists with
     * the size the host publishes. A truncated file used to pass the old
     * "bigger than 1 MB" check and then aborted the whole process in native
     * code, so the size check is the first line of defence.
     */
    fun isInstalled(context: Context, spec: ModelSpec = ModelCatalog.default): Boolean {
        return missingFiles(context, spec).isEmpty()
    }

    fun missingFiles(context: Context, spec: ModelSpec = ModelCatalog.default): List<String> {
        val dir = modelDir(context, spec)
        return spec.requiredFiles
            .filterNot { file ->
                val installed = File(dir, file.name)
                installed.isFile && file.acceptsSize(installed.length())
            }
            .map { it.name }
    }

    /** Deletes files that are the wrong size so a retry starts clean. */
    fun removeBrokenFiles(context: Context, spec: ModelSpec = ModelCatalog.default): List<String> {
        val dir = modelDir(context, spec)
        return spec.requiredFiles.mapNotNull { file ->
            val installed = File(dir, file.name)
            if (installed.isFile && !file.acceptsSize(installed.length())) {
                installed.delete()
                file.name
            } else {
                null
            }
        }
    }

    /** Bytes actually on disk for [spec]; 0 when not installed. */
    fun usedBytes(context: Context, spec: ModelSpec = ModelCatalog.default): Long {
        val dir = modelDir(context, spec)
        if (!dir.isDirectory) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    /** Removes the whole model directory (including .part leftovers). */
    fun delete(context: Context, spec: ModelSpec = ModelCatalog.default): Boolean {
        val dir = modelDir(context, spec)
        if (!dir.isDirectory) return false
        return runCatching { dir.deleteRecursively() }.getOrDefault(false)
    }

    fun installationHint(context: Context, spec: ModelSpec = ModelCatalog.default): String {
        val count = spec.requiredFiles.size
        val countLabel = if (count == 2) "两个文件" else count.toString() + " 个文件"
        return "模型未安装。\n\n需要" + countLabel + "：\n" +
            spec.requiredFiles.joinToString("\n") { it.name } +
            "\n\n放到：\n" +
            modelDir(context, spec).absolutePath +
            "\n\n开发阶段可用 run-as 把模型复制到应用的 files/models/" + spec.dirName + "/。"
    }
}
