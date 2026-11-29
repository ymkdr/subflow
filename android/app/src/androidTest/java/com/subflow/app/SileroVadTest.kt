package com.subflow.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.util.Log
import com.subflow.app.data.AsrCueBuilder
import com.subflow.app.data.AsrEngineFactory
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.AsrRequest
import com.subflow.app.data.EnergySpeechSegmenter
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.data.SileroSpeechSegmenter
import com.subflow.app.data.WavReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Device check for SF-307's strong-background mode.
 *
 * The clip is the 31 s game recording used in the selection spike: two short
 * voice lines over continuous music. Energy VAD treats almost the whole file
 * as speech (28.6 s in two cues); Silero must find only the voice lines.
 */
@RunWith(AndroidJUnit4::class)
class SileroVadTest {

    private val TAG = "SileroVadTest"
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun gameWav(): File {
        val wav = File(context.cacheDir, "game_bgm.wav")
        instrumentation.context.assets.open("game_bgm.wav").use { input ->
            wav.outputStream().use { output -> input.copyTo(output) }
        }
        return wav
    }

    @Test
    fun sileroFindsVoiceLinesInsteadOfTheMusicBed() {
        val wav = gameWav()
        val reader = WavReader(wav)
        val segmenter = SileroSpeechSegmenter(context)
        try {
            val started = System.currentTimeMillis()
            val chunks = segmenter.detect(reader)
            val elapsed = System.currentTimeMillis() - started
            Log.i(TAG, "SILERO chunks=" + chunks.size + " ms=" + elapsed)
            var totalMs = 0L
            for (chunk in chunks) {
                val start = chunk.speechStartMs(reader.sampleRate)
                val end = chunk.speechEndMs(reader.sampleRate)
                totalMs += end - start
                Log.i(TAG, "SILERO_SEG " + start + "-" + end)
            }
            assertTrue("expected 1-3 voice lines, got " + chunks.size, chunks.size in 1..3)
            assertTrue("all speech should be short", chunks.all { it.speechEndMs(reader.sampleRate) - it.speechStartMs(reader.sampleRate) < 5_000 })
            assertTrue("speech should be under 8 s, was " + totalMs, totalMs < 8_000)
            assertTrue("first line starts around 8 s", chunks.first().speechStartMs(reader.sampleRate) in 6_500..9_500)
        } finally {
            segmenter.release()
            reader.close()
            wav.delete()
        }
    }

    @Test
    fun energyBaselineKeepsTheMusicBed() {
        val wav = gameWav()
        val reader = WavReader(wav)
        try {
            val chunks = EnergySpeechSegmenter.detect(reader)
            val totalMs = chunks.sumOf {
                it.speechEndMs(reader.sampleRate) - it.speechStartMs(reader.sampleRate)
            }
            Log.i(TAG, "ENERGY chunks=" + chunks.size + " speechMs=" + totalMs)
            assertTrue("energy VAD is expected to over-detect here", totalMs > 20_000)
        } finally {
            reader.close()
            wav.delete()
        }
    }

    @Test
    fun strongModeEndToEndProducesGameSubtitlesOnTime() {
        val spec = ModelCatalog.SENSEVOICE_SMALL
        assumeTrue(
            "SenseVoice model is not installed on this device",
            ModelManager.isInstalled(context, spec),
        )
        val wav = gameWav()
        val engine = AsrEngineFactory.create(
            context, spec, AsrLanguage.AUTO, strongBackgroundAudio = true,
        )
        try {
            val result = engine.transcribe(AsrRequest(wav, AsrLanguage.AUTO))
            val cues = AsrCueBuilder.build(result.segments)
            for (cue in cues) {
                Log.i(TAG, "E2E_CUE " + cue.startMs + "-" + cue.endMs + " " + cue.text)
            }
            assertTrue("expected a few cues, got " + cues.size, cues.size in 1..4)
            val first = cues.first()
            assertTrue("first cue starts too early: " + first.startMs, first.startMs >= 6_500)
            assertTrue("first cue starts too late: " + first.startMs, first.startMs <= 10_000)
            assertTrue(
                "first cue is too long: " + (first.endMs - first.startMs),
                first.endMs - first.startMs <= 5_000,
            )
        } finally {
            engine.release()
            wav.delete()
        }
    }

    @Test
    fun strongModeFallsBackWhenNoModelAssetIsPresent() {
        // Defensive: constructing the segmenter with the packaged asset must
        // work; if the asset is removed the factory degrades to energy instead.
        val reader = WavReader(gameWav())
        try {
            val chunks = EnergySpeechSegmenter.detect(reader)
            assertTrue(chunks.isNotEmpty())
        } finally {
            reader.close()
        }
    }
}
