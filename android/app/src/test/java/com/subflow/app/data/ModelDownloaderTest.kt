package com.subflow.app.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress

class ModelDownloaderTest {

    private val payload = ByteArray(100) { (it % 251).toByte() }
    private var server: HttpServer? = null

    @After
    fun stopServer() {
        server?.stop(0)
    }

    private fun serve(handler: (HttpExchange) -> Unit): String {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { exchange ->
            try {
                handler(exchange)
            } finally {
                exchange.close()
            }
        }
        s.start()
        server = s
        return "http://127.0.0.1:" + s.address.port
    }

    private fun tempDir(): File =
        File(System.getProperty("java.io.tmpdir"), "subflow-dl-" + System.nanoTime()).apply { mkdirs() }

    private fun spec(url: String, expected: Long = payload.size.toLong()) = ModelSpec(
        id = "test",
        displayName = "测试模型",
        family = ModelFamily.PARAFORMER,
        sizeLabel = "1 KB",
        requiredFiles = listOf(ModelFile("model.bin", expectedBytes = expected)),
        sources = mapOf("model.bin" to listOf(url)),
        available = true,
    )

    @Test
    fun downloadsAndVerifiesSize() {
        val base = serve { ex ->
            val body = payload
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.write(body)
        }
        val dir = tempDir()
        ModelDownloader.installInto(dir, spec(base + "/model.bin"))
        val file = File(dir, "model.bin")
        assertTrue(file.isFile)
        assertEquals(payload.size.toLong(), file.length())
        assertFalse(File(dir, "model.bin.part").exists())
    }

    @Test
    fun rejectsTruncatedBody() {
        // Server advertises 100 bytes but sends 40: the old downloader would
        // have kept the file and the native loader then aborted the process.
        val base = serve { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.write(payload, 0, 40)
        }
        val dir = tempDir()
        val failure = runCatching { ModelDownloader.installInto(dir, spec(base + "/model.bin")) }
        assertTrue(failure.isFailure)
        assertFalse(File(dir, "model.bin").exists())
    }

    @Test
    fun rejectsWrongSize() {
        val base = serve { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.write(payload)
        }
        val dir = tempDir()
        val failure = runCatching {
            ModelDownloader.installInto(dir, spec(base + "/model.bin", expected = 999))
        }
        assertTrue(failure.isFailure)
        assertFalse(File(dir, "model.bin").exists())
        assertFalse(File(dir, "model.bin.part").exists())
    }

    @Test
    fun resumesFromPartFile() {
        val half = 40
        val base = serve { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=" + half)) {
                val rest = payload.size - half
                ex.responseHeaders.add("Content-Range", "bytes " + half + "-" + (payload.size - 1) + "/" + payload.size)
                ex.sendResponseHeaders(206, rest.toLong())
                ex.responseBody.write(payload, half, rest)
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.write(payload)
            }
        }
        val dir = tempDir()
        File(dir, "model.bin.part").writeBytes(payload.copyOfRange(0, half))

        ModelDownloader.installInto(dir, spec(base + "/model.bin"))

        val file = File(dir, "model.bin")
        assertEquals(payload.size.toLong(), file.length())
        assertTrue(file.readBytes().contentEquals(payload))
    }

    @Test
    fun fallsBackToSecondSource() {
        val base = serve { ex ->
            if (ex.requestURI.path.contains("bad")) {
                ex.sendResponseHeaders(404, -1)
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.write(payload)
            }
        }
        val dir = tempDir()
        val spec = spec(base + "/bad").copy(
            sources = mapOf(
                "model.bin" to listOf(base + "/bad", base + "/good"),
            ),
        )
        ModelDownloader.installInto(dir, spec)
        assertEquals(payload.size.toLong(), File(dir, "model.bin").length())
    }
}
