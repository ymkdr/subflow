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
 * SF-402 optional model check: the ~340 MB multilingual streaming model must
 * decode Japanese through the bbpe/zipformer2 configuration.
 *
 * Push test_wavs/ja.wav from the model repo to files/streaming-ja.wav first.
 */
@RunWith(AndroidJUnit4::class)
class MultilingualStreamingSmokeTest {

    @Test
    fun multilingualModelTranscribesJapanese() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val spec = ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL
        assumeTrue("multilingual model not installed", ModelManager.isInstalled(context, spec))
        val wav = File(context.filesDir, "streaming-ja.wav")
        assumeTrue("ja sample missing", wav.isFile)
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
            "MultilingualSmoke",
            "finals=" + finals + " elapsedMs=" + elapsed + " firstTextMs=" + (firstTextAt - startedAt) +
                " audioMs=" + duration,
        )
        val text = finals.joinToString("")
        assertTrue("no speech recognized: " + finals, text.isNotBlank())
        // Japanese sample: expect at least one kana, otherwise the bbpe config is wrong.
        assertTrue("output is not Japanese: " + finals, text.any { it in '\u3040'..'\u30ff' })
    }
}
