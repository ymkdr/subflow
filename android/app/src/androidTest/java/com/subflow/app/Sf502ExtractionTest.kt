package com.subflow.app

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.AudioExtractor
import com.subflow.app.service.OverlaySubtitleService
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/**
 * SF-502a: extraction-only benchmark. Feed a video that was pushed to the
 * app's external files dir; no ASR/model involved, so the stage timings in
 * AudioExtractor's log line are the whole story.
 *
 * Usage:
 *   -e sf502File clip5.mp4 -e sf502Repeat 2
 */
@RunWith(AndroidJUnit4::class)
class Sf502ExtractionTest {

    @Test
    fun extractPushedVideo() {
        val arguments = InstrumentationRegistry.getArguments()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = arguments.getString("sf502File") ?: "clip5.mp4"
        val repeat = (arguments.getString("sf502Repeat")?.toIntOrNull() ?: 1).coerceIn(1, 5)
        val video = File(context.getExternalFilesDir(null), name)
        assumeTrue("$name not pushed", video.isFile)
        val out = File(context.cacheDir, "sf502-extract.wav")

        // Instrumentation alone has no foreground service, and this ROM kills
        // background processes after ~1 minute; the live overlay service keeps
        // the process in the foreground for the duration of the benchmark.
        OverlaySubtitleService.startLive(context)
        Thread.sleep(800)
        try {
        for (run in 1..repeat) {
            if (out.exists()) out.delete()
            val started = System.nanoTime()
            val result = AudioExtractor.extract(context, Uri.fromFile(video), out)
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            Log.i(
                "Sf502",
                "file=" + name + " run=" + run + " extractMs=" + elapsedMs +
                    " durationMs=" + result.durationMs + " wavBytes=" + out.length() +
                    " sha256=" + sha256(out),
            )
        }
        } finally {
            OverlaySubtitleService.stop(context)
            Thread.sleep(500)
        }
        out.delete()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}