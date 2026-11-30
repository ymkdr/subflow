package com.subflow.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

data class HttpResponse(val code: Int, val body: String)

/** Seam for tests: the client never talks to a socket directly. */
interface HttpTransport {
    fun post(url: String, headers: Map<String, String>, body: String): HttpResponse
}

class UrlConnectionTransport : HttpTransport {
    override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 120_000
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        return try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            HttpResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}

data class TranslationRequest(
    val baseUrl: String,
    val model: String,
    val apiKey: String,
    val targetLanguage: String = "简体中文",
    val maxLinesPerBatch: Int = 15,
    val maxCharsPerBatch: Int = 1200,
    /** How many batches may be in flight at once. The model/prompt are unchanged. */
    val maxConcurrency: Int = 3,
    /** Manual overrides; normally empty. */
    val glossary: List<GlossaryTerm> = emptyList(),
    /** Let the client extract proper nouns and pin their Chinese names. */
    val autoGlossary: Boolean = true,
)

data class TranslationResult(
    /** Same length as the input; null means that line failed and keeps its source text. */
    val translations: List<String?>,
    val failedBatches: Int,
    val totalTokens: Int,
)

/**
 * OpenAI-compatible translation client.
 *
 * Token discipline (asked for by the project owner):
 * - blank lines are skipped entirely;
 * - identical lines are translated once and reused;
 * - lines are packed into batches by count and by characters;
 * - only a failed batch is retried, never the successful ones.
 */
class TranslationClient(
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val maxRetries: Int = 2,
) {

    suspend fun translate(
        texts: List<String>,
        request: TranslationRequest,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): TranslationResult = withContext(Dispatchers.IO) {
        require(request.baseUrl.isNotBlank()) { "请先填写 Base URL" }
        require(request.model.isNotBlank()) { "请先填写模型名" }

        val autoTerms = if (request.autoGlossary) {
            runCatching { extractGlossary(texts, request) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val mergedGlossary = (request.glossary + autoTerms.filter { auto ->
            request.glossary.none { it.source.equals(auto.source, ignoreCase = true) }
        }).take(60)
        val effectiveRequest = request.copy(glossary = mergedGlossary)

        val output = arrayOfNulls<String>(texts.size)
        val cache = HashMap<String, String>()
        var failed = 0
        var tokens = 0
        var done = 0

        // Blanks are filled in; identical lines are sent once and reused.
        val uniqueTexts = linkedMapOf<String, MutableList<Int>>()
        for (index in texts.indices) {
            val text = texts[index].trim()
            when {
                text.isEmpty() -> {
                    output[index] = ""
                    done++
                }
                cache.containsKey(text) -> {
                    output[index] = cache[text]
                    done++
                }
                else -> uniqueTexts.getOrPut(text) { mutableListOf() }.add(index)
            }
        }

        val keys = uniqueTexts.keys.toList()
        val pending = ArrayList<PendingBatch>()
        var cursor = 0
        while (cursor < keys.size) {
            val batch = ArrayList<String>()
            var chars = 0
            while (cursor < keys.size && batch.size < request.maxLinesPerBatch) {
                val line = keys[cursor]
                if (batch.isNotEmpty() && chars + line.length > request.maxCharsPerBatch) break
                batch += line
                chars += line.length
                cursor++
            }

            val firstIndex = uniqueTexts[batch.first()]?.minOrNull() ?: 0
            val lastIndex = uniqueTexts[batch.last()]?.maxOrNull() ?: firstIndex
            pending += PendingBatch(
                lines = batch,
                contextBefore = texts.getOrNull(firstIndex - 1),
                contextAfter = texts.getOrNull(lastIndex + 1),
            )
        }

        fun applyBatch(batch: PendingBatch, parsed: BatchResult?) {
            if (parsed == null) {
                // Keep the source text for these lines; the rest still proceeds.
                failed++
            } else {
                if (parsed.tokens > 0) tokens += parsed.tokens
                for ((offset, line) in batch.lines.withIndex()) {
                    val translated = parsed.translations[offset]?.trim().orEmpty()
                    if (translated.isEmpty()) continue
                    cache[line] = translated
                    uniqueTexts[line]?.forEach { index -> output[index] = translated }
                }
            }
            done += batch.lines.sumOf { uniqueTexts[it]?.size ?: 0 }
        }

        val concurrency = request.maxConcurrency.coerceIn(1, 8)
        if (concurrency == 1) {
            // Single-flight keeps request order deterministic (tests, debugging,
            // and providers that dislike parallel calls).
            for (batch in pending) {
                val parsed = requestWithRetry(
                    batch.lines, effectiveRequest, batch.contextBefore, batch.contextAfter,
                )
                applyBatch(batch, parsed)
                onProgress(done, texts.size)
            }
        } else {
            // Batches are independent, so a few can be in flight at once instead
            // of paying the full round-trip 20 times in a row. The model, prompt
            // and batch size are unchanged; only the wall-clock overlap changes.
            // Results are applied in the original order, so cue order is preserved.
            val gate = Semaphore(concurrency)
            val doneCounter = AtomicInteger(0)
            val results = coroutineScope {
                pending.map { batch ->
                    async {
                        gate.withPermit {
                            val parsed = requestWithRetry(
                                batch.lines, effectiveRequest, batch.contextBefore, batch.contextAfter,
                            )
                            val applied = batch.lines.sumOf { uniqueTexts[it]?.size ?: 0 }
                            onProgress(doneCounter.addAndGet(applied), texts.size)
                            parsed
                        }
                    }
                }.awaitAll()
            }
            for ((batch, parsed) in pending.zip(results)) applyBatch(batch, parsed)
            onProgress(done, texts.size)
        }

        TranslationResult(translations = output.toList(), failedBatches = failed, totalTokens = tokens)
    }

    /**
     * One small extra call, only when at least two candidate proper nouns are
     * found. A failure here must never block translation: it just means no
     * auto glossary for this run.
     */
    private fun extractGlossary(
        texts: List<String>,
        request: TranslationRequest,
    ): List<GlossaryTerm> {
        if (texts.size < 2) return emptyList()
        val candidates = AutoGlossary.candidates(texts)
        if (candidates.size < 2) return emptyList()

        val system = "你是影视字幕的术语助手。只输出 JSON，不要解释、不要 Markdown。"
        val user = "从下面的候选词中挑出人名、地名、组织名、作品名等专有名词，" +
            "给出简体中文译名。普通名词、动词、形容词不要收录。\n" +
            "输出格式严格为：{\"terms\":[{\"source\":\"原文\",\"target\":\"中文译名\"}]}\n" +
            "候选词：\n" + candidates.joinToString("\n")
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
        val payload = JSONObject()
            .put("model", request.model)
            .put("messages", messages)
            .put("response_format", JSONObject().put("type", "json_object"))
            .put("temperature", 0.1)
            .put("max_tokens", 800)
        val headers = mutableMapOf("Content-Type" to "application/json; charset=utf-8")
        if (request.apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer " + request.apiKey.trim()
        }
        val response = transport.post(
            TranslationPresets.endpointFor(request.baseUrl),
            headers,
            payload.toString(),
        )
        if (response.code !in 200..299) return emptyList()
        val content = JSONObject(response.body)
            .optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
        return AutoGlossary.parseTerms(content)
    }

    private data class PendingBatch(
        val lines: List<String>,
        val contextBefore: String?,
        val contextAfter: String?,
    )

    private data class BatchResult(val translations: List<String?>, val tokens: Int)

    private fun requestWithRetry(
        lines: List<String>,
        request: TranslationRequest,
        contextBefore: String? = null,
        contextAfter: String? = null,
    ): BatchResult? {
        var lastError: Throwable? = null
        for (attempt in 0..maxRetries) {
            try {
                return requestOnce(lines, request, contextBefore, contextAfter)
            } catch (t: Throwable) {
                lastError = t
                if (attempt < maxRetries) {
                    // 429 means "too many concurrent requests"; back off harder
                    // than a transient network error.
                    val rateLimited = t.message.orEmpty().contains("429")
                    Thread.sleep((if (rateLimited) 2_000L else 600L) * (attempt + 1))
                }
            }
        }
        if (lastError != null) {
            // Caller degrades to the source text; do not abort the whole run.
        }
        return null
    }

    private fun requestOnce(
        lines: List<String>,
        request: TranslationRequest,
        contextBefore: String?,
        contextAfter: String?,
    ): BatchResult {
        val payload = JSONObject()
            .put("model", request.model)
            .put(
                "messages",
                buildMessages(
                    lines, request.targetLanguage, request.glossary,
                    contextBefore, contextAfter,
                ),
            )
            .put("response_format", JSONObject().put("type", "json_object"))
            .put("temperature", 0.2)
            .put("max_tokens", 4096)

        val headers = mutableMapOf(
            "Content-Type" to "application/json; charset=utf-8",
        )
        if (request.apiKey.isNotBlank()) {
            headers["Authorization"] = "Bearer " + request.apiKey.trim()
        }

        val response = transport.post(
            TranslationPresets.endpointFor(request.baseUrl),
            headers,
            payload.toString(),
        )
        if (response.code !in 200..299) {
            error("HTTP " + response.code + "：" + response.body.take(200))
        }

        val root = JSONObject(response.body)
        val content = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
        if (content.isBlank()) error("返回内容为空")

        val map = TranslationParser.parse(content)
        val result = lines.indices.map { map[it] }
        if (result.all { it == null }) error("没有解析到任何译文")

        val tokens = root.optJSONObject("usage")?.optInt("total_tokens", 0) ?: 0
        return BatchResult(result, tokens)
    }

    private fun buildMessages(
        lines: List<String>,
        targetLanguage: String,
        glossary: List<GlossaryTerm>,
        contextBefore: String?,
        contextAfter: String?,
    ): JSONArray {
        val source = JSONArray()
        lines.forEachIndexed { index, line ->
            source.put(JSONObject().put("id", index).put("text", line))
        }
        val system = "你是专业的影视字幕译者。把用户给出的字幕逐条翻译成" + targetLanguage + "。" +
            "译文要像中文母语者写的字幕，避免翻译腔和逐字直译；只输出 JSON，不要解释、不要 Markdown。"
        val glossaryLine = if (glossary.isEmpty()) {
            ""
        } else {
            "术语表（出现源词时必须使用对应译名）：\n" +
                glossary.take(60).joinToString("\n") { term ->
                    term.source + " → " + term.target
                } + "\n"
        }
        val context = buildString {
            if (!contextBefore.isNullOrBlank()) {
                append("上一句（只作语境参考，不要翻译）：")
                append(contextBefore)
                append("\n")
            }
            if (!contextAfter.isNullOrBlank()) {
                append("下一句（只作语境参考，不要翻译）：")
                append(contextAfter)
                append("\n")
            }
        }
        val user = "请逐条翻译下面的字幕，保持 id 一一对应，不要合并、拆分或增删条目。\n" +
            "译文要口语化、简洁，符合中文说话习惯；补全省略的主语/宾语时不要改变原意；" +
            "每条译文尽量完整，不要截断句子；同一人物/事物的称呼前后一致；" +
            "不要添加原文没有的语气词、解释或括号；单条译文尽量不超过原文的 1.3 倍，" +
            "过长时先删虚词，不要合并到下一条；保留人名、数字和专有名词。\n" +
            context +
            glossaryLine +
            "输出格式必须严格为：{\"translations\":[{\"id\":0,\"zh\":\"译文\"}]}\n" +
            "字幕：\n" + source.toString()
        return JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
    }
}

/** Applies translations to cues without ever losing the source text. */
object TranslationMerger {
    fun merge(cues: List<SubtitleCue>, result: TranslationResult): List<SubtitleCue> =
        cues.mapIndexed { index, cue ->
            val line = result.translations.getOrNull(index)
            if (line.isNullOrBlank()) cue else cue.copy(translation = line)
        }
}

/** Parses the model's JSON, tolerating code fences and chatty prefixes. */
object TranslationParser {
    fun parse(content: String): Map<Int, String> {
        var text = content.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start >= 0 && end > start) text = text.substring(start, end + 1)

        val root = JSONObject(text)
        val array = root.optJSONArray("translations")
            ?: throw IllegalArgumentException("返回 JSON 中没有 translations 数组")
        val result = linkedMapOf<Int, String>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optInt("id", -1)
            if (id < 0) continue
            val translated = item.optString("zh")
                .ifBlank { item.optString("text") }
                .ifBlank { item.optString("translation") }
                .trim()
            if (translated.isNotEmpty()) result[id] = translated
        }
        return result
    }
}
