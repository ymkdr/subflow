package com.subflow.app

import android.net.Uri
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.SherpaStreamingRecognizer
import com.subflow.app.data.StreamingSessionCore
import com.subflow.app.data.LiveCaptionHub
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.data.ModelSelection
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.WavReader
import com.subflow.app.service.GenerationService
import com.subflow.app.service.OverlaySubtitleService
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * SF-501 device baseline (Phase 5).
 *
 * Two workloads, both on the real code paths:
 *  - [long30VideoBaseline]: 30-minute H.264/AAC MP4 through the foreground
 *    service (media decode + audio extraction + SenseVoice ASR, translation
 *    skipped). Timing/PSS come from here; temperature/battery are sampled by
 *    tools/sf501-baseline.ps1 over adb at the same time.
 *  - [realtime10Multilingual] / [realtime10Chinese]: 10 minutes of realtime
 *    streaming captions, paced in real time (200 ms chunks) through the same
 *    bounded queue / decode thread shape as LiveCaptionEngine, plus
 *    LiveCaptionHub and the SF-403 live overlay, exactly like
 *    SystemAudioService feeds it during a MediaProjection capture. Unlike the
 *    production wrapper it also counts dropped chunks, decode time and
 *    caption latency. The multilingual (340 MB) model is the one used for
 *    Japanese/English; the 25 MB Chinese model is measured for comparison.
 *
 * Results are written to the app's external files dir as sf501-*.json so the
 * host script can pull them without touching private user data.
 */
@RunWith(AndroidJUnit4::class)
class Sf501BaselineTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val outDir: File? get() = context.getExternalFilesDir(null)

    @After
    fun tearDown() {
        OverlaySubtitleService.stop(context)
    }

    private class PssSampler(private val intervalMs: Long = 2_000) : Thread("sf501-pss") {
        @Volatile private var running = true
        private val samples = mutableListOf<LongArray>()
        private val startedAt = SystemClock.elapsedRealtime()

        override fun run() {
            val info = Debug.MemoryInfo()
            while (running) {
                Debug.getMemoryInfo(info)
                synchronized(samples) {
                    samples += longArrayOf(SystemClock.elapsedRealtime() - startedAt, info.totalPss.toLong())
                }
                try {
                    Thread.sleep(intervalMs)
                } catch (interrupted: InterruptedException) {
                    break
                }
            }
        }

        fun stopAndGet(): List<LongArray> {
            running = false
            interrupt()
            runCatching { join(3_000) }
            synchronized(samples) { return samples.toList() }
        }
    }

    private fun writeResult(name: String, json: JSONObject) {
        val dir = outDir ?: return
        File(dir, name).writeText(json.toString(2))
        android.util.Log.i("Sf501", name + "=" + json.toString())
    }

    private fun pssJson(samples: List<LongArray>): JSONObject {
        val array = JSONArray()
        for (sample in samples) {
            array.put(JSONArray().put(sample[0]).put(sample[1]))
        }
        return JSONObject()
            .put("samples", array)
            .put("peakPssKb", samples.maxOfOrNull { it[1] } ?: 0L)
            .put("endPssKb", samples.lastOrNull()?.get(1) ?: 0L)
    }

    private fun deviceJson(): JSONObject = JSONObject()
        .put("model", Build.MODEL)
        .put("device", Build.DEVICE)
        .put("sdk", Build.VERSION.SDK_INT)
        .put("release", Build.VERSION.RELEASE)
        .put("appVersion", context.packageManager.getPackageInfo(context.packageName, 0).versionName)

    @Test
    fun long30VideoBaseline() {
        val video = File(context.getExternalFilesDir(null), "long30.mp4")
        assumeTrue("long30.mp4 not pushed", video.isFile)
        val language = RecognitionSettings(context).language
        val vadMode = RecognitionSettings(context).vadMode
        val spec = ModelSelection.resolveFor(context, language)
        assumeTrue("ASR model not installed", ModelManager.isInstalled(context, spec))

        // Never resume an old checkpoint: this must be a cold full run.
        GenerationService.cancel(context)
        Thread.sleep(1_000)
        com.subflow.app.data.GenerationStore.clear(
            context, Uri.fromFile(video).toString(), language,
        )
        GenerationHub.reset()

        // ColorOS kills instrumentation processes that only have a foreground
        // service (Cached/nirvana) after ~20 s; a visible overlay window keeps
        // this process alive for the whole 30-minute run.
        OverlaySubtitleService.startLive(context)
        Thread.sleep(800)

        val sampler = PssSampler().also { it.start() }
        val cpuBefore = Process.getElapsedCpuTime()
        val startedAt = System.currentTimeMillis()
        GenerationService.start(
            context,
            Uri.fromFile(video),
            video.name,
            audioOnly = false,
            skipTranslation = true,
            restart = true,
        )

        val deadline = startedAt + 15 * 60_000
        var done: com.subflow.app.data.GenerationStatus.Done? = null
        var failure: String? = null
        while (System.currentTimeMillis() < deadline) {
            val status = GenerationHub.status.value
            if (status is com.subflow.app.data.GenerationStatus.Done) {
                done = status
                break
            }
            if (status is com.subflow.app.data.GenerationStatus.Failed) {
                failure = status.message
                break
            }
            Thread.sleep(500)
        }
        val elapsedMs = System.currentTimeMillis() - startedAt
        val cpuMs = Process.getElapsedCpuTime() - cpuBefore
        val pss = sampler.stopAndGet()

        val json = deviceJson()
            .put("test", "long30-video")
            .put("videoBytes", video.length())
            .put("language", language.name)
            .put("vadMode", vadMode.name)
            .put("asrModel", spec.id)
            .put("elapsedMs", elapsedMs)
            .put("cpuMs", cpuMs)
            .put("cues", done?.cues?.size ?: -1)
            .put("note", done?.note)
            .put("failure", failure)
            .put("pss", pssJson(pss))
        writeResult("sf501-long30.json", json)

        assertTrue("generation failed: " + failure + " / timeout=" + (done == null), done != null)
        assertTrue("no cues", done!!.cues.isNotEmpty())
    }

    private fun realtime10(spec: com.subflow.app.data.ModelSpec, label: String) {
        val wav = File(context.getExternalFilesDir(null), "long10.wav")
        assumeTrue("long10.wav not pushed", wav.isFile)
        assumeTrue("streaming model not installed", ModelManager.isInstalled(context, spec))

        LiveCaptionHub.reset()
        OverlaySubtitleService.startLive(context)
        Thread.sleep(1_500)

        // Warm the model first so init time and steady-state cost stay separate.
        val initStarted = System.currentTimeMillis()
        val port = SherpaStreamingRecognizer.open(context, spec)
        assumeTrue("streaming model failed to open", port != null)
        val session = StreamingSessionCore(port!!)
        val initMs = System.currentTimeMillis() - initStarted

        val sampler = PssSampler().also { it.start() }
        val cpuBefore = Process.getElapsedCpuTime()
        val reader = WavReader(wav)
        val sampleRate = reader.sampleRate
        val chunkSamples = sampleRate / 5 // 200 ms, same as SystemAudioService
        // 10 minutes by default; -e sf501Seconds 30 shortens it for a smoke run.
        val seconds = InstrumentationRegistry.getArguments().getString("sf501Seconds")
            ?.toIntOrNull()?.coerceIn(5, 600) ?: 600
        val totalChunks = (seconds * 1000L / 200L).toInt()

        // Same thread/queue shape as LiveCaptionEngine (bounded queue, drop
        // when behind), but observable: we can count drops and measure decode
        // time + caption latency instead of guessing.
        val queue = ArrayBlockingQueue<FloatArray>(8)
        val running = AtomicBoolean(true)
        val submitted = AtomicInteger()
        val dropped = AtomicInteger()
        val decoded = AtomicInteger()
        val decodeTotalMs = AtomicLong()
        val decodeMaxMs = AtomicLong()
        val updateCount = AtomicInteger()
        val finalCount = AtomicInteger()
        val firstTextMs = AtomicLong()
        val maxLatencyMs = AtomicLong()
        val latencySumMs = AtomicLong()
        val latencyCount = AtomicInteger()
        val startedAt = SystemClock.elapsedRealtime()
        // When each 200 ms chunk was handed to the queue, so latency can be
        // measured from capture to display (endMs/200 identifies the chunk).
        val submittedAtMs = LongArray(totalChunks)

        val decoder = Thread({
            while (running.get()) {
                val chunk = try {
                    queue.poll(200, TimeUnit.MILLISECONDS)
                } catch (interrupted: InterruptedException) {
                    break
                } ?: continue
                val decodeStarted = SystemClock.elapsedRealtime()
                val updates = runCatching { session.accept(chunk) }.getOrDefault(emptyList())
                val decodeMs = SystemClock.elapsedRealtime() - decodeStarted
                decoded.incrementAndGet()
                decodeTotalMs.addAndGet(decodeMs)
                decodeMaxMs.set(maxOf(decodeMaxMs.get(), decodeMs))
                if (updates.isNotEmpty()) {
                    updateCount.addAndGet(updates.size)
                    finalCount.addAndGet(updates.count { it.isFinal })
                    LiveCaptionHub.onUpdates(updates)
                    val now = SystemClock.elapsedRealtime()
                    if (firstTextMs.get() == 0L && updates.any { it.text.isNotBlank() }) {
                        firstTextMs.set(now - startedAt)
                    }
                    for (update in updates) {
                        val chunkIndex = (update.endMs / 200L).toInt() - 1
                        if (chunkIndex in 0 until totalChunks) {
                            val submittedAt = submittedAtMs[chunkIndex]
                            if (submittedAt > 0L) {
                                val latency = now - submittedAt
                                latencySumMs.addAndGet(latency)
                                latencyCount.incrementAndGet()
                                maxLatencyMs.set(maxOf(maxLatencyMs.get(), latency))
                            }
                        }
                    }
                }
            }
        }, "sf501-decode")
        decoder.start()

        try {
            for (index in 0 until totalChunks) {
                val target = startedAt + index * 200L
                val chunk = reader.read(index.toLong() * chunkSamples, chunkSamples)
                if (chunk.isEmpty()) break
                val wait = target - SystemClock.elapsedRealtime()
                if (wait > 0) Thread.sleep(wait)
                submittedAtMs[index] = SystemClock.elapsedRealtime()
                if (!queue.offer(chunk)) dropped.incrementAndGet()
                submitted.incrementAndGet()
            }
            // Give the decoder a moment to drain the last seconds of audio.
            val drainDeadline = SystemClock.elapsedRealtime() + 5_000
            while (queue.isNotEmpty() && SystemClock.elapsedRealtime() < drainDeadline) {
                Thread.sleep(100)
            }
        } finally {
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            running.set(false)
            decoder.interrupt()
            runCatching { decoder.join(3_000) }
            val cpuMs = Process.getElapsedCpuTime() - cpuBefore
            session.close()
            reader.close()
            OverlaySubtitleService.stop(context)
            Thread.sleep(800)
            val pss = sampler.stopAndGet()
            val decodedCount = decoded.get().coerceAtLeast(1)
            val json = deviceJson()
                .put("test", "realtime" + seconds + "-" + label)
                .put("requestedSeconds", seconds)
                .put("audioMs", elapsedMs)
                .put("model", spec.id)
                .put("initMs", initMs)
                .put("chunksSubmitted", submitted.get())
                .put("chunksDropped", dropped.get())
                .put("chunksDecoded", decoded.get())
                .put("decodeAvgMs", decodeTotalMs.get() / decodedCount)
                .put("decodeMaxMs", decodeMaxMs.get())
                .put("updates", updateCount.get())
                .put("finals", finalCount.get())
                .put("firstTextMs", firstTextMs.get())
                .put("maxLatencyMs", maxLatencyMs.get())
                .put("avgLatencyMs", if (latencyCount.get() > 0) latencySumMs.get() / latencyCount.get() else -1)
                .put("cpuMs", cpuMs)
                .put("pss", pssJson(pss))
            writeResult("sf501-realtime10-" + label + ".json", json)
            assertTrue("no caption text in " + seconds + " s", updateCount.get() > 0)
        }
    }

    /** The model used for Japanese/English live captions (340 MB). */
    @Test
    fun realtime10Multilingual() = realtime10(ModelCatalog.STREAMING_ZIPFORMER_MULTILINGUAL, "multilingual")

    /** The small Chinese-only model (25 MB), for comparison. */
    @Test
    fun realtime10Chinese() = realtime10(ModelCatalog.STREAMING_ZIPFORMER_ZH, "zh")
}