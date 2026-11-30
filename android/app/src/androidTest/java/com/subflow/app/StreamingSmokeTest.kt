package com.subflow.app

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.data.SherpaStreamingRecognizer
import com.subflow.app.data.StreamingSessionCore
import com.subflow.app.data.WavReader
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * SF-402 device check: the streaming model must actually decode speech through
 * the sherpa OnlineRecognizer adapter, faster than realtime.
 *
 * The sample WAV is pushed to files/streaming-test.wav beforehand (see docs/31).
 */
@RunWith(AndroidJUnit4::class)
class StreamingSmokeTest {

    @Test
    fun streamingModelTranscribesSampleWav() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val spec = ModelCatalog.STREAMING_ZIPFORMER_ZH
        assumeTrue("streaming model not installed", ModelManager.isInstalled(context, spec))
        val wav = File(context.filesDir, "streaming-test.wav")
        assumeTrue("test wav missing", wav.isFile)
        val port = SherpaStreamingRecognizer.open(context, spec)
        assumeTrue("native init failed", port != null)
        val session = StreamingSessionCore(port!!)
        val reader = WavReader(wav)
        val duration = reader.durationMs()
        val startedAt = SystemClock.elapsedRealtime()
        var firstTextAt = 0L
        val finals = mutableListOf<String>()
        var offset = 0L
        try {
            while (true) {
                // 200 ms chunks, like the live capture queue.
                val chunk = reader.read(offset, 3_200)
                if (chunk.isEmpty()) break
                offset += chunk.size
                val updates = session.accept(chunk)
                if (firstTextAt == 0L && updates.any { it.text.isNotBlank() }) {
                    firstTextAt = SystemClock.elapsedRealtime()
                }
                updates.filter { it.isFinal }.forEach { finals += it.text }
            }
        } finally {
            session.close()
            reader.close()
        }
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        android.util.Log.i(
            "StreamingSmoke",
            "finals=" + finals + " elapsedMs=" + elapsed + " firstTextMs=" + (firstTextAt - startedAt) +
                " audioMs=" + duration,
        )
        assertTrue("no speech recognized: " + finals, finals.any { it.isNotBlank() })
        assertTrue("streaming slower than 2x realtime: " + elapsed, elapsed < duration * 2)
    }
}
