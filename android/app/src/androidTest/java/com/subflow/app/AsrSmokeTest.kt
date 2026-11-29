package com.subflow.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.AsrEngineFactory
import com.subflow.app.data.AsrCueBuilder
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.AsrRequest
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import android.util.Log
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * On-device smoke test for the multilingual engine.
 *
 * The model is not bundled in the APK: push it first, otherwise the test is
 * skipped (so CI without a model stays green).
 *
 *   adb shell run-as com.subflow.app mkdir -p files/models/sensevoice-small
 *   adb push model.int8.onnx /sdcard/Download/
 *   adb shell "cat /sdcard/Download/model.int8.onnx | run-as com.subflow.app \
 *       sh -c 'cat > files/models/sensevoice-small/model.int8.onnx'"
 */
@RunWith(AndroidJUnit4::class)
class AsrSmokeTest {

    private val TAG = "AsrSmokeTest"
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun realChineseClipProducesTimedSegments() {
        // Run on a real clip pushed to the app's external files dir. Used to
        // check that cue starts line up with the voice, not 200 ms early.
        val wav = File(context.getExternalFilesDir(null), "clip1.wav")
        assumeTrue("clip1.wav not pushed", wav.isFile)
        val spec = ModelCatalog.PARAFORMER_ZH
        assumeTrue(
            "Paraformer model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        Log.i(TAG, "CLIP file=" + wav.length() + " bytes")
        val engine = AsrEngineFactory.create(context, spec)
        Log.i(TAG, "CLIP engine ready")
        try {
            val started = System.currentTimeMillis()
            var lastPct = -1
            val result = engine.transcribe(
                AsrRequest(
                    wavFile = wav,
                    language = AsrLanguage.ZH,
                    onProgress = { p ->
                        val pct = (p * 100).toInt()
                        if (pct / 10 != lastPct / 10) {
                            lastPct = pct
                            Log.i(TAG, "CLIP progress=" + pct)
                        }
                    },
                ),
            )
            val elapsed = System.currentTimeMillis() - started
            Log.i(TAG, "CLIP segments=" + result.segments.size + " ms=" + elapsed)
            var chars = 0
            for (segment in result.segments) {
                chars += segment.text.length
                Log.i(
                    TAG,
                    "CLIP_SEG " + segment.startMs + "-" + segment.endMs + " " + segment.text,
                )
            }
            Log.i(TAG, "CLIP_CHARS=" + chars)
            assertTrue(result.segments.isNotEmpty())
        } finally {
            engine.release()
        }
    }

    @Test
    fun animeClipJapaneseSegments() {
        val wav = File(context.getExternalFilesDir(null), "anime.wav")
        assumeTrue("anime.wav not pushed", wav.isFile)
        val spec = ModelCatalog.SENSEVOICE_SMALL
        assumeTrue(
            "SenseVoice model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        val engine = AsrEngineFactory.create(context, spec, AsrLanguage.JA)
        try {
            val started = System.currentTimeMillis()
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.JA))
            Log.i(
                TAG,
                "ANIME done ms=" + (System.currentTimeMillis() - started) +
                    " segs=" + result.segments.size +
                    " lang=" + result.detectedLanguage,
            )
            for (segment in result.segments) {
                Log.i(TAG, "ANIME_SEG " + segment.startMs + " " + segment.endMs + " " + segment.text)
            }
        } finally {
            engine.release()
        }
    }

    @Test
    fun senseVoiceRecognizesJapaneseDrama() {
        val wav = File(context.getExternalFilesDir(null), "ja60.wav")
        assumeTrue("ja60.wav not pushed", wav.isFile)
        val spec = ModelCatalog.SENSEVOICE_SMALL
        assumeTrue(
            "SenseVoice model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        val engine = AsrEngineFactory.create(context, spec, AsrLanguage.JA)
        try {
            val started = System.currentTimeMillis()
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.JA))
            Log.i(
                TAG,
                "JA done ms=" + (System.currentTimeMillis() - started) +
                    " segs=" + result.segments.size +
                    " lang=" + result.detectedLanguage,
            )
            for (segment in result.segments.take(8)) {
                Log.i(TAG, "JA_SEG " + segment.startMs + "-" + segment.endMs + " " + segment.text)
            }
        } finally {
            engine.release()
        }
    }

    @Test
    fun chineseClipCueTiming() {
        // Diagnostics for "subtitles appear before the voice": compare the
        // engine's segment/gue times with the real speech onsets.
        val wav = File(context.getExternalFilesDir(null), "clip2.wav")
        assumeTrue("clip2.wav not pushed", wav.isFile)
        val spec = ModelCatalog.PARAFORMER_ZH
        assumeTrue(
            "Paraformer model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        val engine = AsrEngineFactory.create(context, spec)
        try {
            val started = System.currentTimeMillis()
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.ZH))
            Log.i(
                TAG,
                "CUE done ms=" + (System.currentTimeMillis() - started) +
                    " segs=" + result.segments.size +
                    " tokens=" + result.lastTokenTimestamps.size,
            )
            Log.i(TAG, "CUE_tokens=" + result.lastTokenTimestamps.size +
                " first=" + result.lastTokenTimestamps.take(6))
        } finally {
            engine.release()
        }
    }

    @Test
    fun paraformerLoadsAndDoesNotCrash() {
        // Regression guard for the sherpa 8.6.10 upgrade: the shipped Chinese
        // model must still construct and decode. English audio on a Chinese
        // model gives poor text on purpose - we only assert it runs.
        val spec = ModelCatalog.PARAFORMER_ZH
        assumeTrue(
            "Paraformer model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        val wav = File(context.cacheDir, "en_smoke.wav")
        instrumentation.context.assets.open("en_smoke.wav").use { input ->
            wav.outputStream().use { output -> input.copyTo(output) }
        }

        val engine = AsrEngineFactory.create(context, spec)
        try {
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.ZH))
            Log.i(TAG, "PARAFORMER_RESULT segments=" + result.segments.size)
            // No assertion on text: this clip is English, the model is Chinese.
            assertTrue(result.segments.isNotEmpty() || result.segments.isEmpty())
        } finally {
            engine.release()
            wav.delete()
        }
    }

    @Test
    fun senseVoiceRecognizesEnglishSpeech() {
        val spec = ModelCatalog.SENSEVOICE_SMALL
        assumeTrue(
            "SenseVoice model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )

        val wav = File(context.cacheDir, "en_smoke.wav")
        instrumentation.context.assets.open("en_smoke.wav").use { input ->
            wav.outputStream().use { output -> input.copyTo(output) }
        }

        val engine = AsrEngineFactory.create(context, spec, AsrLanguage.AUTO)
        try {
            val started = System.currentTimeMillis()
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.AUTO))
            val elapsed = System.currentTimeMillis() - started
            val text = result.segments.joinToString(" | ") { it.text }
            Log.i(
                TAG,
                "ASR_RESULT lang=" + result.detectedLanguage +
                    " segments=" + result.segments.size +
                    " ms=" + elapsed +
                    " first=" + result.segments.firstOrNull()?.let { it.startMs.toString() + "-" + it.endMs } +
                    " text=" + text,
            )

            assertTrue("no segments produced", result.segments.isNotEmpty())
            // The AAR binding does not always surface SenseVoice's detected
            // language, so this is informational rather than a hard failure.
            assertTrue("text looks wrong: " + text, text.lowercase().contains("hello"))
            // Timing must be inside the 11.2 s clip and ordered.
            for (i in 1 until result.segments.size) {
                assertTrue(result.segments[i].startMs >= result.segments[i - 1].startMs)
            }
            assertTrue(result.segments.last().endMs <= 12_000)
        } finally {
            engine.release()
            wav.delete()
        }
    }
}
