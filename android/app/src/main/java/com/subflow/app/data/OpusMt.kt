package com.subflow.app.data

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.LongBuffer
import kotlin.math.min

/**
 * Offline machine translation with OPUS-MT (Marian) models exported to ONNX.
 *
 * Why not ML Kit: its models are served from Google, which is unreachable on
 * many networks in mainland China. These models come from hf-mirror, run fully
 * on device, and need no account.
 *
 * Only two pairs are wired: Japanese -> English and English -> Chinese, so a
 * Japanese video is translated through English. Short subtitle lines make the
 * pivot acceptable, and it keeps the download at roughly 110 MB per stage
 * instead of shipping a multilingual model.
 */
object OpusMt {

    const val PAIR_JA_EN = "ja-en"
    const val PAIR_EN_ZH = "en-zh"

    data class ModelFile(val url: String, val name: String, val bytes: Long)

    private fun files(pair: String): List<ModelFile> {
        val base = "https://hf-mirror.com/Xenova/opus-mt-" + pair + "/resolve/main/"
        return when (pair) {
            PAIR_JA_EN -> listOf(
                ModelFile(base + "onnx/encoder_model_quantized.onnx", "encoder.onnx", 50_705_822),
                ModelFile(base + "onnx/decoder_model_quantized.onnx", "decoder.onnx", 57_631_042),
                ModelFile(base + "tokenizer.json", "tokenizer.json", 5_991_485),
                ModelFile(base + "config.json", "config.json", 1_376),
            )
            PAIR_EN_ZH -> listOf(
                ModelFile(base + "onnx/encoder_model_quantized.onnx", "encoder.onnx", 52_899_742),
                ModelFile(base + "onnx/decoder_model_quantized.onnx", "decoder.onnx", 58_440_000),
                ModelFile(base + "tokenizer.json", "tokenizer.json", 6_231_000),
                ModelFile(base + "config.json", "config.json", 1_400),
            )
            else -> emptyList()
        }
    }

    private fun dir(context: Context, pair: String) = File(context.filesDir, "opus/" + pair)

    fun isInstalled(context: Context, pair: String): Boolean {
        val files = files(pair)
        if (files.isEmpty()) return false
        val dir = dir(context, pair)
        return files.all { file ->
            val target = File(dir, file.name)
            target.isFile && target.length() > 0
        }
    }

    /** Total bytes still missing for the given pairs. */
    fun missingBytes(context: Context, pairs: List<String>): Long =
        pairs.sumOf { pair ->
            val dir = dir(context, pair)
            files(pair).sumOf { file ->
                val target = File(dir, file.name)
                if (target.isFile && target.length() > 0) 0L else file.bytes
            }
        }

    /** Downloads every file that is missing; progress is 0..1 across all pairs. */
    fun download(
        context: Context,
        pairs: List<String>,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean = { false },
    ): Result<Unit> = runCatching {
        val all = pairs.flatMap { pair -> files(pair).map { pair to it } }
        val total = all.sumOf { (pair, file) ->
            val target = File(dir(context, pair), file.name)
            if (target.isFile && target.length() > 0) 0L else file.bytes
        }.coerceAtLeast(1L)
        var done = 0L
        for ((pair, file) in all) {
            if (isCancelled()) error("已取消")
            val target = File(dir(context, pair), file.name)
            if (target.isFile && target.length() > 0) continue
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, target.name + ".part")
            val connection = (URL(file.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SubFlow")
            }
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        if (isCancelled()) error("已取消")
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(min(1f, done.toFloat() / total.toFloat()))
                    }
                }
            }
            connection.disconnect()
            if (temp.length() <= 0) error("下载失败：" + file.name)
            if (!temp.renameTo(target)) error("无法保存 " + file.name)
        }
        onProgress(1f)
    }

    // ---------------------------------------------------------------------
    // Inference
    // ---------------------------------------------------------------------

    private class Direction(context: Context, pair: String) {
        private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
        private val tokenizer: OpusMtTokenizer
        private val encoder: OrtSession
        private val decoder: OrtSession
        private val startId: Long
        private val eosId: Int
        private val padId: Long

        init {
            val dir = dir(context, pair)
            tokenizer = OpusMtTokenizer.fromJson(File(dir, "tokenizer.json").readText())
            val config = JSONObject(File(dir, "config.json").readText())
            startId = config.optLong("decoder_start_token_id", 60715L)
            eosId = config.optInt("eos_token_id", 0)
            padId = config.optLong("pad_token_id", startId)
            val options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(4)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            encoder = env.createSession(File(dir, "encoder.onnx").absolutePath, options)
            decoder = env.createSession(File(dir, "decoder.onnx").absolutePath, options)
        }

        /** Greedy batch translation; preserves input order. */
        fun translate(texts: List<String>, maxLength: Int = 96): List<String> {
            if (texts.isEmpty()) return emptyList()
            val encoded = texts.map { text -> tokenizer.encode(text).toList() + eosId }
            val results = ArrayList<String>(texts.size)
            for (batch in encoded.chunked(8)) {
                results.addAll(translateBatch(batch, maxLength))
            }
            return results
        }

        private fun translateBatch(batch: List<List<Int>>, maxLength: Int): List<String> {
            val batchSize = batch.size
            val srcLen = batch.maxOf { it.size }.coerceAtLeast(1)
            val inputIds = LongArray(batchSize * srcLen) { padId }
            val mask = LongArray(batchSize * srcLen)
            batch.forEachIndexed { row, ids ->
                ids.forEachIndexed { col, id ->
                    inputIds[row * srcLen + col] = id.toLong()
                    mask[row * srcLen + col] = 1L
                }
            }
            val inputTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(inputIds),
                longArrayOf(batchSize.toLong(), srcLen.toLong()),
            )
            val maskTensor = OnnxTensor.createTensor(
                env,
                LongBuffer.wrap(mask),
                longArrayOf(batchSize.toLong(), srcLen.toLong()),
            )
            val hidden = encoder.run(
                mapOf("input_ids" to inputTensor, "attention_mask" to maskTensor),
            ).use { output ->
                (output[0].value as Array<Array<FloatArray>>)
            }
            inputTensor.close()

            val generated = Array(batchSize) { ArrayList<Long>() }
            val finished = BooleanArray(batchSize)
            var step = 0
            while (step < maxLength && finished.any { !it }) {
                val decLen = step + 1
                val decIds = LongArray(batchSize * decLen) { padId }
                for (row in 0 until batchSize) {
                    decIds[row * decLen] = startId
                    generated[row].forEachIndexed { index, id ->
                        decIds[row * decLen + index + 1] = id
                    }
                }
                val decTensor = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(decIds),
                    longArrayOf(batchSize.toLong(), decLen.toLong()),
                )
                val hiddenDim = if (hidden.isNotEmpty() && hidden[0].isNotEmpty()) hidden[0][0].size else 512
                val hiddenFlat = FloatArray(batchSize * srcLen * hiddenDim)
                var offset = 0
                for (row in 0 until batchSize) {
                    for (col in 0 until srcLen) {
                        val vector = hidden[row][col]
                        System.arraycopy(vector, 0, hiddenFlat, offset, minOf(vector.size, hiddenDim))
                        offset += hiddenDim
                    }
                }
                val hiddenTensor = OnnxTensor.createTensor(
                    env,
                    java.nio.FloatBuffer.wrap(hiddenFlat),
                    longArrayOf(batchSize.toLong(), srcLen.toLong(), hiddenDim.toLong()),
                )
                val logits = decoder.run(
                    mapOf(
                        "encoder_attention_mask" to maskTensor,
                        "input_ids" to decTensor,
                        "encoder_hidden_states" to hiddenTensor,
                    ),
                ).use { output ->
                    (output[0].value as Array<Array<FloatArray>>)
                }
                decTensor.close()
                hiddenTensor.close()
                for (row in 0 until batchSize) {
                    if (finished[row]) continue
                    val vector = logits[row][decLen - 1]
                    var best = 0
                    for (i in 1 until vector.size) {
                        if (vector[i] > vector[best]) best = i
                    }
                    if (best == eosId || generated[row].size >= maxLength) {
                        finished[row] = true
                    } else {
                        generated[row].add(best.toLong())
                    }
                }
                step++
            }
            maskTensor.close()
            return generated.map { ids ->
                tokenizer.decode(ids.map { it.toInt() }.toIntArray())
            }
        }

    }

    private val directions = HashMap<String, Direction>()

    @Synchronized
    private fun direction(context: Context, pair: String): Direction =
        directions.getOrPut(pair) { Direction(context, pair) }

    /** Which model pairs a source language needs to reach Chinese. */
    fun pairsFor(source: String): List<String>? = when (source.lowercase()) {
        "ja", "jpn", "日语", "japanese" -> listOf(PAIR_JA_EN, PAIR_EN_ZH)
        "en", "eng", "英语", "english" -> listOf(PAIR_EN_ZH)
        else -> null
    }

    fun isReady(context: Context, source: String): Boolean {
        val pairs = pairsFor(source) ?: return false
        return pairs.all { isInstalled(context, it) }
    }

    /**
     * Translates subtitle lines to Chinese. Returns null when the models for
     * this language are not installed.
     */
    fun translate(
        context: Context,
        texts: List<String>,
        source: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<String>? {
        val pairs = pairsFor(source) ?: return null
        if (!pairs.all { isInstalled(context, it) }) return null
        android.util.Log.i("SubFlowMt", "translate start source=" + source + " lines=" + texts.size)
        var current = texts
        for (pair in pairs) {
            val started = System.currentTimeMillis()
            current = runCatching { direction(context, pair).translate(current) }
                .onFailure { error ->
                    android.util.Log.e("SubFlowMt", "pair " + pair + " failed", error)
                }
                .getOrThrow()
            android.util.Log.i(
                "SubFlowMt",
                "pair " + pair + " done ms=" + (System.currentTimeMillis() - started),
            )
            onProgress(pairs.indexOf(pair) + 1, pairs.size)
        }
        return current
    }

    fun close() {
        directions.clear()
    }
}
