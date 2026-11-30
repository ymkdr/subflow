package com.subflow.app.data

import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TranslationClientTest {

    private class FakeTransport(
        private val handler: (Int, String) -> HttpResponse,
    ) : HttpTransport {
        val bodies = mutableListOf<String>()
        override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse {
            bodies += body
            return handler(bodies.size - 1, body)
        }
    }

    private fun reply(content: String, tokens: Int = 12): HttpResponse {
        val body = JSONObject()
            .put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", content))))
            .put("usage", JSONObject().put("total_tokens", tokens))
            .toString()
        return HttpResponse(200, body)
    }

    private fun translations(count: Int): String {
        val array = JSONArray()
        for (i in 0 until count) array.put(JSONObject().put("id", i).put("zh", "译" + i))
        return JSONObject().put("translations", array).toString()
    }

    private fun request(
        maxLines: Int = 15,
        maxChars: Int = 1200,
        maxConcurrency: Int = 1,
    ) = TranslationRequest(
        baseUrl = "https://api.example.com/v1",
        model = "test-model",
        apiKey = "sk-test",
        maxLinesPerBatch = maxLines,
        maxCharsPerBatch = maxChars,
        maxConcurrency = maxConcurrency,
    )

    @Test
    fun splitsIntoBatchesAndKeepsOrder() = runTest {
        val transport = FakeTransport { _, _ -> reply(translations(3)) }
        val client = TranslationClient(transport, maxRetries = 0)
        val result = client.translate(listOf("a", "b", "c", "d", "e", "f", "g"), request(maxLines = 3))

        assertEquals(3, transport.bodies.size)
        assertEquals(7, result.translations.size)
        assertEquals("译0", result.translations[0])
        assertEquals("译2", result.translations[5])
        assertEquals(0, result.failedBatches)
        assertTrue(result.totalTokens > 0)
    }

    @Test
    fun translatesDuplicateLinesOnlyOnce() = runTest {
        val transport = FakeTransport { _, _ -> reply(translations(1)) }
        val client = TranslationClient(transport, maxRetries = 0)
        val result = client.translate(listOf("hello", "hello", "" ), request())

        assertEquals(1, transport.bodies.size)
        assertEquals("译0", result.translations[0])
        assertEquals("译0", result.translations[1])
        assertEquals("", result.translations[2])
    }

    @Test
    fun keepsSourceWhenBatchFails() = runTest {
        // First batch succeeds, second batch always fails.
        val transport = FakeTransport { call, _ ->
            if (call == 0) reply(translations(2)) else HttpResponse(500, "boom")
        }
        val client = TranslationClient(transport, maxRetries = 1)
        val result = client.translate(listOf("a", "b", "c", "d"), request(maxLines = 2))

        assertEquals("译0", result.translations[0])
        assertNull(result.translations[2])
        assertEquals(1, result.failedBatches)
        // 1 successful call + 2 attempts for the failing batch.
        assertEquals(3, transport.bodies.size)
    }

    @Test
    fun retriesThenSucceeds() = runTest {
        val transport = FakeTransport { call, _ ->
            if (call == 0) HttpResponse(503, "busy") else reply(translations(2))
        }
        val client = TranslationClient(transport, maxRetries = 2)
        val result = client.translate(listOf("a", "b"), request())

        assertEquals(2, transport.bodies.size)
        assertEquals(0, result.failedBatches)
        assertEquals("译1", result.translations[1])
    }

    @Test
    fun endpointAddsChatCompletionsOnce() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            TranslationPresets.endpointFor("https://api.deepseek.com/v1/"),
        )
        assertEquals(
            "https://x/chat/completions",
            TranslationPresets.endpointFor("https://x/chat/completions"),
        )
    }

    @Test
    fun putsGlossaryIntoThePrompt() = runTest {
        var body = ""
        val transport = FakeTransport { _, captured ->
            body = captured
            reply(translations(1))
        }
        val client = TranslationClient(transport, maxRetries = 0)
        client.translate(
            listOf("Kubera appears"),
            request().copy(glossary = listOf(GlossaryTerm("Kubera", "库贝拉"))),
        )
        assertTrue("prompt has no glossary: " + body, body.contains("术语表"))
        assertTrue(body.contains("Kubera → 库贝拉"))
    }

    @Test
    fun extractsProperNounsAndPinsTheirTranslation() = runTest {
        var bodies = mutableListOf<String>()
        val transport = FakeTransport { call, body ->
            bodies += body
            if (call == 0) {
                val terms = JSONArray()
                    .put(JSONObject().put("source", "リリー").put("target", "莉莉"))
                    .put(JSONObject().put("source", "クベラ").put("target", "库贝拉"))
                reply(JSONObject().put("terms", terms).toString())
            } else {
                reply(translations(2))
            }
        }
        val client = TranslationClient(transport, maxRetries = 0)
        client.translate(
            listOf("リリーお姉さん", "クベラとリリー"),
            request(),
        )
        assertEquals(2, bodies.size)
        assertTrue("glossary not pinned in batch", bodies[1].contains("リリー → 莉莉"))
        assertTrue(bodies[1].contains("クベラ → 库贝拉"))
    }

    @Test
    fun runsBatchesConcurrentlyButKeepsOrder() = runTest {
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val transport = object : HttpTransport {
            override fun post(url: String, headers: Map<String, String>, body: String): HttpResponse {
                val now = active.incrementAndGet()
                peak.updateAndGet { maxOf(it, now) }
                try {
                    Thread.sleep(120)
                    val user = JSONObject(body)
                        .getJSONArray("messages")
                        .getJSONObject(1)
                        .getString("content")
                    val lines = Regex("\"id\":\\d+").findAll(user).count()
                    return reply(translations(lines))
                } finally {
                    active.decrementAndGet()
                }
            }
        }
        val client = TranslationClient(transport, maxRetries = 0)
        val result = client.translate(
            (1..15).map { "line" + it },
            request(maxLines = 5, maxConcurrency = 3),
        )

        assertEquals(15, result.translations.size)
        assertEquals(0, result.failedBatches)
        assertEquals("译0", result.translations[0])
        assertTrue("batches did not overlap: peak=" + peak.get(), peak.get() >= 2)
    }

    @Test
    fun parsesFencedAndNoisyJson() {
        val map = TranslationParser.parse("```json\n{\"translations\":[{\"id\":0,\"zh\":\"你好\"}]}\n```")
        assertEquals("你好", map[0])
    }
}