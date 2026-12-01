package com.subflow.app

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStore
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.service.GenerationService
import com.subflow.app.service.OverlaySubtitleService
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Exercises the real foreground service: it must finish and publish a result
 * even when nobody is looking at the UI.
 */
@RunWith(AndroidJUnit4::class)
class GenerationServiceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun tearDown() {
        OverlaySubtitleService.stop(context)
    }

    /** Starts the job and returns immediately, so the process can be killed. */
    @Test
    fun startLongJobOnly() {
        val wav = File(context.getExternalFilesDir(null), "clip1.wav")
        assumeTrue("clip1.wav not pushed", wav.isFile)
        assumeTrue(
            "multilingual model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        GenerationHub.reset()
        GenerationService.start(
            context, Uri.fromFile(wav), "clip1.wav", audioOnly = true, skipTranslation = true,
        )
        Thread.sleep(3_000)
    }

    /** Runs after a force-stop; must finish from the checkpoint. */
    @Test
    fun resumeLongJobAndFinish() {
        val wav = File(context.getExternalFilesDir(null), "clip1.wav")
        assumeTrue("clip1.wav not pushed", wav.isFile)
        assumeTrue(
            "multilingual model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        GenerationHub.reset()
        GenerationService.start(
            context, Uri.fromFile(wav), "clip1.wav", audioOnly = true, skipTranslation = true,
        )

        val deadline = System.currentTimeMillis() + 240_000
        var done: GenerationStatus.Done? = null
        while (System.currentTimeMillis() < deadline) {
            val status = GenerationHub.status.value
            if (status is GenerationStatus.Done) { done = status; break }
            if (status is GenerationStatus.Failed) error("failed: " + status.message)
            Thread.sleep(500)
        }
        assertTrue("did not finish", done != null)
        assertTrue("no cues", done!!.cues.isNotEmpty())
    }

    /** SF-205: 30-minute audio benchmark (memory/time are sampled by adb). */
    @Test
    fun longVideoBenchmark() {
        val wav = File(context.getExternalFilesDir(null), "long30.wav")
        assumeTrue("long30.wav not pushed", wav.isFile)
        assumeTrue(
            "multilingual model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        val language = com.subflow.app.data.RecognitionSettings(context).language
        GenerationStore.clear(context, Uri.fromFile(wav).toString(), language)
        GenerationHub.reset()

        val started = System.currentTimeMillis()
        GenerationService.start(
            context, Uri.fromFile(wav), "long30.wav", audioOnly = true, skipTranslation = true,
        )

        val deadline = started + 20 * 60_000
        var done: GenerationStatus.Done? = null
        while (System.currentTimeMillis() < deadline) {
            val status = GenerationHub.status.value
            if (status is GenerationStatus.Done) { done = status; break }
            if (status is GenerationStatus.Failed) error("failed: " + status.message)
            Thread.sleep(1_000)
        }
        val elapsed = (System.currentTimeMillis() - started) / 1000
        android.util.Log.i("LongBench", "elapsedSec=" + elapsed + " cues=" + (done?.cues?.size ?: -1))
        assertTrue("did not finish in 20 min", done != null)
        assertTrue("no cues", done!!.cues.isNotEmpty())
    }

    /** Regression: cancelling while a native ASR decode is running must not crash. */
    @Test
    fun cancelDuringAsrDoesNotCrash() {
        val wav = File(context.getExternalFilesDir(null), "long10.wav")
        assumeTrue("long10.wav not pushed", wav.isFile)
        assumeTrue(
            "multilingual model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        GenerationHub.reset()
        // Keep the process visible: ColorOS otherwise kills instrumentation
        // processes with only a foreground service after a few seconds.
        OverlaySubtitleService.startLive(context)
        Thread.sleep(800)
        GenerationService.start(
            context, Uri.fromFile(wav), "long10.wav", audioOnly = true,
            skipTranslation = true, restart = true,
        )

        val deadline = System.currentTimeMillis() + 90_000
        while (System.currentTimeMillis() < deadline) {
            val status = GenerationHub.status.value
            if (status is GenerationStatus.Running && status.stage.contains("识别语音")) break
            if (status is GenerationStatus.Failed) error("failed before ASR: " + status.message)
            Thread.sleep(250)
        }
        val running = GenerationHub.status.value
        check(running is GenerationStatus.Running && running.stage.contains("识别语音")) {
            "ASR did not start: " + running
        }

        GenerationService.cancel(context)
        Thread.sleep(6_000)

        val status = GenerationHub.status.value
        android.util.Log.i("CancelTest", "status after cancel: " + status)
        assertTrue("cancel should publish Failed, got " + status, status is GenerationStatus.Failed)
        assertTrue(
            "message should say cancelled: " + (status as GenerationStatus.Failed).message,
            status.message.contains("取消"),
        )
    }

    @Test
    fun cancelKeepsCheckpointForRetry() {
        val wav = File(context.getExternalFilesDir(null), "clip1.wav")
        assumeTrue("clip1.wav not pushed", wav.isFile)
        assumeTrue(
            "multilingual model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        val language = com.subflow.app.data.RecognitionSettings(context).language
        GenerationStore.clear(context, Uri.fromFile(wav).toString(), language)

        GenerationHub.reset()
        GenerationService.start(
            context, Uri.fromFile(wav), "clip1.wav", audioOnly = true, skipTranslation = true,
        )
        Thread.sleep(4_000)
        GenerationService.cancel(context)
        Thread.sleep(3_000)

        assertTrue(
            "cancel should publish a failure",
            GenerationHub.status.value is GenerationStatus.Failed,
        )
        val checkpoint = GenerationStore.load(context, Uri.fromFile(wav).toString(), language)
        assertTrue("checkpoint should survive cancel", checkpoint != null && checkpoint.doneChunks > 0)
    }

    @Test
    fun servicePublishesDoneForAWavFile() {
        val wav = File(context.getExternalFilesDir(null), "anime.wav")
        assumeTrue("anime.wav not pushed", wav.isFile)
        assumeTrue(
            "SenseVoice model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )

        // Translation is covered by unit tests; ask the service to skip it via
        // an intent extra instead of touching the user's saved settings.
        GenerationHub.reset()
        GenerationService.start(
            context,
            Uri.fromFile(wav),
            "anime.wav",
            audioOnly = true,
            skipTranslation = true,
        )

        val deadline = System.currentTimeMillis() + 180_000
        var done: GenerationStatus.Done? = null
        while (System.currentTimeMillis() < deadline) {
            val status = GenerationHub.status.value
            if (status is GenerationStatus.Done) {
                done = status
                break
            }
            if (status is GenerationStatus.Failed) {
                throw AssertionError("service failed: " + status.message)
            }
            Thread.sleep(500)
        }

        assertTrue("generation did not finish in time", done != null)
        assertTrue("no cues produced", done!!.cues.isNotEmpty())
        org.junit.Assert.assertEquals(
            "Done must carry the video that produced it",
            Uri.fromFile(wav).toString(),
            done!!.videoUri,
        )
    }

    @Test
    fun startingNewJobClearsStaleDoneFromPreviousVideo() {
        // Regression: after generating A, selecting B used to let B's progress
        // screen consume A's Done (lastVideoUri had already become B) and open
        // the player for B with A's subtitles.
        val staleUri = "content://stale/video-a"
        GenerationHub.publish(
            GenerationStatus.Done(emptyList(), note = null, videoUri = staleUri),
        )
        GenerationHub.lastVideoUri = Uri.parse(staleUri)

        val wav = File(context.cacheDir, "en_smoke.wav")
        if (!wav.isFile) {
            InstrumentationRegistry.getInstrumentation().context.assets.open("en_smoke.wav").use { input ->
                wav.outputStream().use { output -> input.copyTo(output) }
            }
        }
        assumeTrue(
            "SenseVoice model not installed",
            ModelManager.isInstalled(context, ModelCatalog.SENSEVOICE_SMALL),
        )
        GenerationService.start(
            context,
            Uri.fromFile(wav),
            "en_smoke.wav",
            audioOnly = true,
            skipTranslation = true,
            restart = true,
        )
        Thread.sleep(300)
        val current = GenerationHub.status.value
        assertTrue("stale Done survived a new job: " + current, current !is GenerationStatus.Done)
        GenerationService.cancel(context)
        wav.delete()
    }
}