package com.subflow.app.data

import android.content.Context
import java.io.File

/**
 * Model files shipped inside the APK for the offline build.
 *
 * The standard APK downloads its model; that fails on restricted networks.
 * The offline APK carries the Chinese model in assets, and this copies it
 * into the normal model directory on first run, so the rest of the app does
 * not need to know which build it is.
 */
object BundledModel {

    private const val ROOT = "bundled-model"

    fun isAvailable(context: Context, spec: ModelSpec = ModelCatalog.default): Boolean =
        runCatching {
            val present = context.assets.list(ROOT + "/" + spec.dirName)?.toSet().orEmpty()
            spec.requiredFiles.all { it.name in present }
        }.getOrDefault(false)

    fun install(
        context: Context,
        spec: ModelSpec = ModelCatalog.default,
        onProgress: (Float) -> Unit = {},
    ) {
        val dir = ModelManager.modelDir(context, spec)
        dir.mkdirs()
        val totalBytes = spec.requiredFiles.sumOf { it.expectedBytes.coerceAtLeast(1L) }
        var copied = 0L

        for (file in spec.requiredFiles) {
            val target = File(dir, file.name)
            if (target.isFile && file.acceptsSize(target.length())) {
                copied += target.length()
                continue
            }
            val temp = File(dir, file.name + ".tmp")
            context.assets.open(ROOT + "/" + spec.dirName + "/" + file.name).use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (totalBytes > 0L) onProgress((copied.toFloat() / totalBytes).coerceIn(0f, 1f))
                    }
                }
            }
            if (!file.acceptsSize(temp.length())) {
                val actual = temp.length()
                temp.delete()
                error("内置模型文件不完整：" + file.name + "（" + actual + " 字节）")
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
        onProgress(1f)
    }
}
