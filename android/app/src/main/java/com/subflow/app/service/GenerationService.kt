package com.subflow.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.subflow.app.MainActivity
import com.subflow.app.R
import com.subflow.app.data.AsrCueBuilder
import com.subflow.app.data.AsrEngine
import com.subflow.app.data.AsrEngineFactory
import com.subflow.app.data.AsrRequest
import com.subflow.app.data.AudioExtractor
import com.subflow.app.data.AsrResume
import com.subflow.app.data.GenerationCheckpoint
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStore
import com.subflow.app.data.MediaIdentity
import com.subflow.app.data.MediaIdentityReader
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.GlossaryStore
import com.subflow.app.data.ModelManager
import com.subflow.app.data.ModelSelection
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.TranslationResult
import com.subflow.app.data.TranslationClient
import com.subflow.app.data.TranslationMerger
import com.subflow.app.data.TranslationRequest
import com.subflow.app.data.TranslationSettings
import com.subflow.app.data.VadMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Runs recognition + translation as a foreground service.
 *
 * Before this, the pipeline lived in a Compose LaunchedEffect: leaving the
 * screen or locking the phone cancelled it, and aggressive ROMs killed the
 * process outright. A foreground service with an ongoing notification is the
 * Android-sanctioned way to keep working while the screen is off.
 */
class GenerationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var skipTranslation = false
    private var restart = false
    private var currentUri: String? = null
    private var lastProgress = -1

    // Held so cancel/destroy can free native resources even if the coroutine is
    // blocked inside a native decode and cannot reach its finally block yet.
    private var engineRef: AsrEngine? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            cancelWork("已取消")
            return START_NOT_STICKY
        }
        val uri = intent?.getStringExtra(EXTRA_URI)?.let(Uri::parse)
        Log.i(TAG, "start uri=" + uri + " current=" + currentUri + " active=" + (job?.isActive == true))
        // Re-entering the screen must not restart a job that is already running.
        if (uri != null && uri.toString() == currentUri && job?.isActive == true) {
            return START_NOT_STICKY
        }
        val name = intent?.getStringExtra(EXTRA_NAME).orEmpty()
        val audioOnly = intent?.getBooleanExtra(EXTRA_AUDIO_ONLY, false) ?: false
        // SF-401: capture already produced the 16 kHz WAV; skip extraction and
        // the content-URI identity check (a file:// URI has no size metadata).
        val wavPath = intent?.getStringExtra(EXTRA_WAV_PATH)
        skipTranslation = (intent?.getBooleanExtra(EXTRA_SKIP_TRANSLATION, false) ?: false) ||
            !TranslationSettings(applicationContext).generateTranslate
        restart = intent?.getBooleanExtra(EXTRA_RESTART, false) ?: false
        if (uri == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        currentUri = uri.toString()
        GenerationHub.lastVideoUri = uri
        GenerationHub.lastVideoName = name
        GenerationHub.lastAudioOnly = audioOnly
        // Clear any Done from the previous video before the UI can observe it.
        GenerationHub.publish(GenerationStatus.Running("准备中…", 0f))
        startForeground(NOTIFICATION_ID, buildNotification("准备中…", 0))
        acquireWakeLock()
        job?.cancel()
        job = scope.launch { run(uri, name, audioOnly, wavPath) }
        return START_NOT_STICKY
    }

    private suspend fun run(uri: Uri, name: String, audioOnly: Boolean, wavPath: String? = null) {
        var engine: AsrEngine? = null
        var wav: File? = null
        try {
            val jobContext = currentCoroutineContext()
            val recognition = RecognitionSettings(applicationContext)
            val language = recognition.language
            val vadMode = recognition.vadMode
            Log.i(TAG, "vadMode=" + vadMode + " language=" + language)
            val spec = ModelSelection.resolveFor(applicationContext, language)
            publish("检查模型…", 0.02f)
            if (!ModelManager.isInstalled(applicationContext, spec)) {
                throw IllegalStateException("模型未安装，请回到应用里下载。")
            }

            // Resume only for the same video, same language, and with the
            // extracted audio still on disk.
            val key = uri.toString()
            val providedWav = wavPath?.let(::File)?.takeIf { it.isFile }
            val target = providedWav ?: GenerationStore.wavFile(applicationContext, key)
            val identity = if (providedWav != null) {
                MediaIdentity(providedWav.length(), providedWav.lastModified())
            } else {
                MediaIdentityReader.of(applicationContext, uri)
            }
            val existing = if (restart || providedWav != null) {
                null
            } else {
                GenerationStore.load(applicationContext, key, language)
            }
            val resumable = existing != null &&
                existing.vadMode == vadMode.name &&
                File(existing.wavPath).isFile &&
                existing.doneChunks > 0 &&
                MediaIdentityReader.matches(
                    MediaIdentity(existing.sizeBytes, existing.lastModified),
                    identity,
                )
            val resume = if (resumable) {
                AsrResume(existing!!.doneChunks, existing.segments)
            } else {
                GenerationStore.clear(applicationContext, key, language)
                null
            }

            wav = target
            val audioStarted = System.currentTimeMillis()
            if (resume != null) {
                publish("继续上次进度（已识别 " + resume.doneChunks + " 段）…", 0.28f)
            } else {
                publish(if (audioOnly) "读取音频…" else "提取音轨…", 0.05f)
                if (providedWav != null) {
                    // Already a 16 kHz mono WAV from the capture service.
                } else if (audioOnly && name.endsWith(".wav", ignoreCase = true)) {
                    applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("无法读取音频文件")
                } else {
                    AudioExtractor.extract(
                        applicationContext, uri, target,
                        onProgress = { p -> publish("提取音轨…", 0.05f + p * 0.2f) },
                        shouldStop = { !jobContext.isActive },
                    )
                }
            }
            Log.i(TAG, "stage=audio ms=" + (System.currentTimeMillis() - audioStarted) +
                " bytes=" + target.length())

            publish("加载本地语音模型…", 0.28f)
            engine = AsrEngineFactory.create(
                applicationContext,
                spec,
                language,
                strongBackgroundAudio = vadMode == VadMode.STRONG_BGM,
            )
            engineRef = engine

            publish("识别语音（本地）…", 0.3f)
            val asrStarted = System.currentTimeMillis()
            val result = engine.transcribe(
                AsrRequest(
                    wavFile = target,
                    language = language,
                    onProgress = { p -> publish("识别语音（本地）…", 0.3f + p * 0.5f) },
                    resume = resume,
                    shouldStop = { !jobContext.isActive },
                    onCheckpoint = { done, segments ->
                        GenerationStore.save(
                            applicationContext,
                            GenerationCheckpoint(
                                uri = key,
                                videoName = name,
                                audioOnly = audioOnly,
                                language = language.name,
                                wavPath = target.absolutePath,
                                doneChunks = done,
                                totalChunks = 0,
                                segments = segments,
                                updatedAt = System.currentTimeMillis(),
                                sizeBytes = identity.sizeBytes,
                                lastModified = identity.lastModified,
                                vadMode = vadMode.name,
                            ),
                        )
                    },
                ),
            )

            Log.i(TAG, "stage=asr ms=" + (System.currentTimeMillis() - asrStarted) +
                " segments=" + result.segments.size)
            publish("生成字幕时间轴…", 0.82f)
            var cues = AsrCueBuilder.build(result.segments)
            if (cues.isEmpty()) {
                fail("没有识别到有效语音。可能是纯音乐、音量太小或模型与语言不匹配。")
                return
            }

            val translation = TranslationSettings(applicationContext)
            val preset = translation.preset()
            val sourceTag = when (language) {
                com.subflow.app.data.AsrLanguage.JA -> "ja"
                com.subflow.app.data.AsrLanguage.EN -> "en"
                else -> "ja"
            }
            val remoteReady = translation.effectiveBaseUrl().isNotBlank() &&
                translation.effectiveModel().isNotBlank() &&
                (!preset.requiresKey || translation.apiKey().isNotBlank())
            // B56 "hybrid": offline by default; fall back to the API model when
            // the pair has no offline model or the user explicitly chose remote.
            val offlineFirst = translation.engine == TranslationSettings.ENGINE_OFFLINE &&
                com.subflow.app.data.OpusMt.pairsFor(sourceTag) != null &&
                com.subflow.app.data.OpusMt.isReady(applicationContext, sourceTag)
            var usedOffline = false
            val canTranslate = !skipTranslation && language != com.subflow.app.data.AsrLanguage.ZH &&
                (offlineFirst || remoteReady)
            var note: String? = null
            if (canTranslate) {
                publish("翻译为中文…", 0.85f)
                val translateStarted = System.currentTimeMillis()
                var translated: TranslationResult? = null
                if (offlineFirst) {
                    val outputs = runCatching {
                        com.subflow.app.data.OpusMt.translate(
                            context = applicationContext,
                            texts = cues.map { it.text },
                            source = sourceTag,
                        ) { _, _ -> publish("离线翻译…", 0.9f) }
                    }.getOrNull()
                    if (outputs != null) {
                        translated = TranslationResult(
                            translations = outputs,
                            failedBatches = 0,
                            totalTokens = 0,
                        )
                        usedOffline = true
                    } else {
                        note = "离线翻译失败（模型文件缺失或运行出错），已改用在线模型。" +
                            if (!remoteReady) "在线模型也没配置，字幕保留原文；可在设置里切换翻译方式。" else ""
                    }
                }
                if (translated == null && remoteReady) {
                    translated = TranslationClient().translate(
                        texts = cues.map { it.text },
                        request = TranslationRequest(
                            baseUrl = translation.effectiveBaseUrl(),
                            model = translation.effectiveModel(),
                            apiKey = translation.apiKey(),
                            glossary = GlossaryStore(applicationContext).terms(),
                            autoGlossary = translation.autoGlossary,
                        ),
                    ) { done, total ->
                        publish("翻译为中文…", 0.85f + 0.15f * done / total.coerceAtLeast(1))
                    }
                }
                Log.i(TAG, "stage=translate ms=" + (System.currentTimeMillis() - translateStarted) +
                    " cues=" + cues.size + " offline=" + usedOffline +
                    " failed=" + (translated?.failedBatches ?: -1))
                if (translated != null) {
                    if (translated.failedBatches > 0) {
                        note = "有 " + translated.failedBatches + " 批翻译失败，这些字幕保留原文。"
                    }
                    cues = TranslationMerger.merge(cues, translated)
                }
            }

            // SF-401 capture results are kept as "capture" subtitle projects so
            // they can be shown over the same video via the SF-403 overlay.
            if (providedWav != null) {
                runCatching {
                    SubtitleProjectStore.save(
                        applicationContext,
                        "capture:" + System.currentTimeMillis(),
                        name.removeSuffix(".wav"),
                        cues,
                        kind = SavedSubtitleProject.KIND_CAPTURE,
                    )
                }
            }
            GenerationStore.clear(applicationContext, key, language)
            runCatching { target.delete() }
            GenerationHub.publish(GenerationStatus.Done(cues, note, key))
            notify("完成", "共 " + cues.size + " 条字幕", 100)
        } catch (t: Throwable) {
            // Cancellation is expected; everything else gets an actionable text.
            if (t is kotlinx.coroutines.CancellationException) {
                fail("已取消")
            } else {
                fail(com.subflow.app.data.UserError.messageFor(t))
            }
        } finally {
            currentUri = null
            releaseEngine()
            // Keep the extracted WAV on failure/cancel: the checkpoint points at
            // it and resuming would otherwise have to decode the video again.
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun publish(stage: String, progress: Float) {
        GenerationHub.publish(GenerationStatus.Running(stage, progress.coerceIn(0f, 1f)))
        val percent = (progress * 100).toInt()
        if (percent != lastProgress) {
            lastProgress = percent
            notify(stage, percent.toString() + "%", percent)
            // Visible in logcat so we can tell "work stalled" apart from
            // "the system stopped redrawing the notification".
            Log.i(TAG, "progress " + percent + "% " + stage)
        }
    }

    private fun fail(message: String) {
        GenerationHub.publish(GenerationStatus.Failed(message))
        notify("生成失败", message.take(60), 100)
    }

    private fun cancelWork(note: String) {
        job?.cancel()
        // Do NOT release the engine here: a blocking native decode may still be
        // running and freeing the recognizer under it caused a native crash
        // (tombstone 2026-12-01, sherpa OfflineRecognizer.decode). The job's
        // finally block releases it after the current chunk returns.
        if (job?.isActive != true) {
            releaseEngine()
            releaseWakeLock()
        }
        GenerationHub.publish(GenerationStatus.Failed(note))
        stopForegroundCompat()
        stopSelf()
    }

    private fun releaseEngine() {
        runCatching { engineRef?.release() }
        engineRef = null
    }

    private fun notify(title: String, text: String, progress: Int) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(title, progress, text))
    }

    private fun buildNotification(stage: String, progress: Int, text: String? = null): Notification {
        ensureChannel()
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_GENERATION, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this, 1,
            Intent(this, GenerationService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SubFlow · " + stage)
            .setContentText(text ?: "正在本地生成字幕")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(
                Notification.Action.Builder(null, "取消", cancel).build(),
            )
        if (progress in 0..100) builder.setProgress(100, progress, false)
        return builder.build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "字幕生成", NotificationManager.IMPORTANCE_LOW).apply {
                description = "生成字幕时的进度与取消"
                setShowBadge(false)
            },
        )
    }

    /**
     * Keeps the CPU awake while working. Without this the screen-off CPU
     * suspend froze recognition halfway, which looked like "the task stops
     * after a while in background".
     */
    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "subflow:generation").apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L)
        }
        Log.i(TAG, "wakeLock acquired")
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        job?.cancel()
        // Same rule as cancelWork: never free native ASR resources while a
        // blocking decode is still using them.
        if (job?.isActive != true) {
            releaseEngine()
            releaseWakeLock()
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "subflow_generation"
        private const val NOTIFICATION_ID = 42
        const val ACTION_CANCEL = "com.subflow.app.CANCEL_GENERATION"
        private const val TAG = "GenerationService"
        const val EXTRA_URI = "uri"
        const val EXTRA_NAME = "name"
        const val EXTRA_AUDIO_ONLY = "audio_only"
        const val EXTRA_SKIP_TRANSLATION = "skip_translation"
        const val EXTRA_RESTART = "restart"
        const val EXTRA_WAV_PATH = "wav_path"

        fun start(
            context: Context,
            uri: Uri,
            name: String,
            audioOnly: Boolean,
            skipTranslation: Boolean = false,
            restart: Boolean = false,
            wavPath: String? = null,
        ) {
            GenerationHub.onNewGenerationStarted()
            val intent = Intent(context, GenerationService::class.java).apply {
                putExtra(EXTRA_URI, uri.toString())
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_AUDIO_ONLY, audioOnly)
                putExtra(EXTRA_SKIP_TRANSLATION, skipTranslation)
                putExtra(EXTRA_RESTART, restart)
                wavPath?.let { putExtra(EXTRA_WAV_PATH, it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun cancel(context: Context) {
            context.startService(
                Intent(context, GenerationService::class.java).setAction(ACTION_CANCEL),
            )
        }
    }
}
