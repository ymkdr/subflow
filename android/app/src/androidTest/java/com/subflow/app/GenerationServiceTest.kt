package com.subflow.app

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.service.GenerationService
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
    }
}
