package com.subflow.app.data

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * B56: on-device translation.
 *
 * Models come from ML Kit and are downloaded once per language pair; after that
 * everything runs locally, no key and no network. Quality is below a large
 * model, which is why the app offers "hybrid": this engine by default, the
 * configured API model when the user switches to it.
 */
object OfflineTranslator {

    /** Language codes used by the rest of the app -> ML Kit codes. */
    fun mlKitCode(tag: String): String? = when (tag.lowercase()) {
        "ja", "jpn", "日语", "japanese" -> TranslateLanguage.JAPANESE
        "en", "eng", "英语", "english" -> TranslateLanguage.ENGLISH
        "ko", "kor", "韩语", "korean" -> TranslateLanguage.KOREAN
        "zh", "chi", "zho", "cmn", "中文" -> TranslateLanguage.CHINESE
        else -> null
    }

    fun isSupported(source: String, target: String = "zh"): Boolean =
        mlKitCode(source) != null && mlKitCode(target) != null

    private val clients = mutableMapOf<String, Translator>()

    private fun client(source: String, target: String): Translator? {
        val sourceCode = mlKitCode(source) ?: return null
        val targetCode = mlKitCode(target) ?: return null
        if (sourceCode == targetCode) return null
        val key = sourceCode + "->" + targetCode
        return clients.getOrPut(key) {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(sourceCode)
                    .setTargetLanguage(targetCode)
                    .build(),
            )
        }
    }

    /** Downloads the pair's models once; call before translating. */
    suspend fun prepare(source: String, target: String = "zh"): Boolean = withContext(Dispatchers.IO) {
        val translator = client(source, target) ?: return@withContext false
        runCatching {
            translator.downloadModelIfNeeded(
                DownloadConditions.Builder().build(),
            ).awaitTask()
        }.isSuccess
    }

    suspend fun translate(
        texts: List<String>,
        source: String,
        target: String = "zh",
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): TranslationResult = withContext(Dispatchers.IO) {
        val translator = client(source, target)
            ?: return@withContext TranslationResult(
                translations = List(texts.size) { null },
                failedBatches = 1,
                totalTokens = 0,
            )
        val ready = runCatching {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitTask()
        }.isSuccess
        if (!ready) {
            return@withContext TranslationResult(
                translations = List(texts.size) { null },
                failedBatches = 1,
                totalTokens = 0,
            )
        }
        val out = ArrayList<String?>(texts.size)
        var failed = 0
        var done = 0
        for (text in texts) {
            if (text.isBlank()) {
                out += null
            } else {
                val result = runCatching { translator.translate(text).awaitTask() }.getOrNull()
                if (result.isNullOrBlank()) failed++ else out += result
                if (result.isNullOrBlank()) out += null
            }
            done++
            onProgress(done, texts.size)
        }
        TranslationResult(translations = out, failedBatches = if (failed > 0) 1 else 0, totalTokens = 0)
    }

    fun close() {
        clients.values.forEach { runCatching { it.close() } }
        clients.clear()
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { error -> cont.resumeWithException(error) }
    addOnCanceledListener { cont.cancel() }
}
