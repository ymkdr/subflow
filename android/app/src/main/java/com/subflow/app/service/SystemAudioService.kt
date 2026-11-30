package com.subflow.app.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.subflow.app.MainActivity
import com.subflow.app.data.CaptureHub
import com.subflow.app.data.CaptureStatus
import com.subflow.app.data.LiveCaptionEngine
import com.subflow.app.data.LiveCaptionHub
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelManager
import com.subflow.app.data.OverlayHub
import com.subflow.app.data.OverlayStatus
import com.subflow.app.data.SystemAudioRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * SF-401: captures the audio of OTHER apps into a WAV, then hands it to the
 * existing generation pipeline.
 *
 * Rules that are easy to get wrong (Android 10+):
 *  - must be a foreground service of type mediaProjection BEFORE getMediaProjection();
 *  - the projection token is single-use, so every recording needs fresh consent;
 *  - a MediaProjection.Callback must be registered (mandatory since Android 14);
 *  - apps can opt out of being captured, so silence is a normal outcome.
 */
class SystemAudioService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var projection: MediaProjection? = null
    private var recorder: SystemAudioRecorder? = null
    private var captureFile: File? = null
    private var liveEngine: LiveCaptionEngine? = null
    private var tick: Job? = null
    private var finishing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopAndHandOff()
                return START_NOT_STICKY
            }
        }
        if (recorder != null) return START_NOT_STICKY
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            CaptureHub.publish(CaptureStatus.Failed("没有获得录屏/录音授权"))
            stopSelf()
            return START_NOT_STICKY
        }
        // startForeground FIRST: getMediaProjection throws SecurityException otherwise.
        // It can still fail when consent was cancelled/half-finished and the
        // projection appop is missing; that must not crash the app.
        val foreground = runCatching { startInForeground() }
        if (foreground.isFailure) {
            Log.e(TAG, "startForeground failed", foreground.exceptionOrNull())
            CaptureHub.publish(
                CaptureStatus.Failed("录屏/录音授权无效，请重新点「开始录制」并完成系统授权。"),
            )
            stopSelf()
            return START_NOT_STICKY
        }
        if (!begin(resultCode, resultData)) {
            CaptureHub.publish(
                CaptureStatus.Failed("无法开始采集系统音频。可能是设备不支持，或录制权限被拒绝。"),
            )
            releaseAll()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun begin(resultCode: Int, data: Intent): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Log.w(TAG, "AudioPlaybackCapture requires API 29")
            return false
        }
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "RECORD_AUDIO not granted")
            return false
        }
        val manager = getSystemService(MediaProjectionManager::class.java) ?: return false
        val newProjection = manager.getMediaProjection(resultCode, data) ?: return false
        projection = newProjection
        newProjection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    // The user revoked the capture from the system UI.
                    Log.i(TAG, "projection stopped by system")
                    if (!finishing) stopAndHandOff()
                }
            },
            Handler(Looper.getMainLooper()),
        )
        val file = File(captureDir(), "capture-" + System.currentTimeMillis() + ".wav")
        captureFile = file
        val newRecorder = SystemAudioRecorder(newProjection, file)
        if (!newRecorder.start()) {
            runCatching { newProjection.stop() }
            projection = null
            return false
        }
        recorder = newRecorder

        // SF-402: live captions need the optional 25 MB streaming model.
        // Without it recording still works and the batch pipeline runs later.
        LiveCaptionHub.reset()
        val language = com.subflow.app.data.RecognitionSettings(this).language
        val streamingSpec = com.subflow.app.data.LiveModelSelection.specFor(language)
        if (streamingSpec != null && ModelManager.isInstalled(this, streamingSpec)) {
            val engine = runCatching { LiveCaptionEngine(this, streamingSpec) }.getOrNull()
            if (engine != null && engine.active) {
                liveEngine = engine
                newRecorder.onSamples = { samples -> engine.submit(samples) }
                Log.i(TAG, "live captions enabled")
            } else {
                engine?.close()
                Log.w(TAG, "live caption engine unavailable")
            }
        } else {
            Log.i(TAG, "live captions off: language=" + language + " spec=" + streamingSpec?.id)
        }

        CaptureHub.publish(CaptureStatus.Recording(0L, 0f))
        startTicking()
        Log.i(TAG, "capture started file=" + file.absolutePath)
        return true
    }

    private fun startTicking() {
        tick?.cancel()
        tick = scope.launch {
            while (isActive) {
                val rec = recorder ?: break
                val elapsed = (SystemClock.elapsedRealtime() - rec.startedAtUptime)
                CaptureHub.publish(CaptureStatus.Recording(elapsed, rec.level))
                updateNotification(elapsed)
                delay(500)
            }
        }
    }

    private fun stopAndHandOff() {
        if (finishing) return
        finishing = true
        tick?.cancel()
        tick = null
        liveEngine?.close()
        liveEngine = null
        LiveCaptionHub.reset()
        val rec = recorder
        recorder = null
        val file = captureFile
        captureFile = null
        val duration = rec?.let { active ->
            active.stop()
            active.durationMs()
        } ?: 0L
        runCatching { projection?.stop() }
        projection = null
        // If the live overlay was started for this capture, close it with the
        // recording (a project-based overlay stays untouched).
        val overlay = OverlayHub.status.value
        if (overlay is OverlayStatus.Showing && overlay.projectName == "实时字幕") {
            runCatching { OverlaySubtitleService.stop(this) }
        }
        CaptureHub.publish(CaptureStatus.Finishing)
        Log.i(TAG, "capture stopped ms=" + duration + " file=" + file?.absolutePath)

        if (file == null || !file.isFile || duration < MIN_CAPTURE_MS) {
            if (file != null) runCatching { file.delete() }
            CaptureHub.publish(
                CaptureStatus.Failed(
                    if (duration < MIN_CAPTURE_MS) "录制时间太短（至少 2 秒），没有音轨可识别。"
                    else "没有录制到音频文件。",
                ),
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        // Hand off while this service is still foreground, so the system does
        // not reject startForegroundService() with the background-start rule.
        val started = runCatching {
            GenerationService.start(
                context = this,
                uri = Uri.fromFile(file),
                name = "系统音频-" + android.text.format.DateFormat.format("HHmmss", System.currentTimeMillis()) + ".wav",
                audioOnly = true,
                wavPath = file.absolutePath,
            )
        }
        if (started.isFailure) {
            Log.e(TAG, "generation start failed", started.exceptionOrNull())
            CaptureHub.publish(
                CaptureStatus.Failed(
                    "音频已录好，但无法启动字幕生成。回到 App 后重试（文件保留在缓存里）。",
                ),
            )
        } else {
            // The generation screen takes over from here; do not leave the
            // capture screen stuck on "正在收尾…".
            CaptureHub.publish(CaptureStatus.Idle)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun captureDir(): File {
        val dir = File(cacheDir, "captures")
        dir.mkdirs()
        return dir
    }

    // ------------------------------------------------------------- notification

    private fun startInForeground() {
        ensureChannel()
        val notification = buildNotification(0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(elapsedMs: Long) {
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(elapsedMs)) }
    }

    private fun buildNotification(elapsedMs: Long): Notification {
        val seconds = elapsedMs / 1000L
        val text = String.format("%d:%02d", seconds / 60, seconds % 60) +
            " · 正在录制其他应用的声音"
        val open = PendingIntent.getActivity(
            this, 30,
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_CAPTURE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 31,
            Intent(this, SystemAudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SubFlow · 录制系统音频")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "停止并生成字幕", stop).build())
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "录制系统音频", NotificationManager.IMPORTANCE_LOW).apply {
                description = "录制其他应用声音时显示时长和停止按钮"
                setShowBadge(false)
            },
        )
    }

    private fun releaseAll() {
        tick?.cancel()
        tick = null
        recorder = null
        captureFile = null
        runCatching { projection?.stop() }
        projection = null
    }

    override fun onDestroy() {
        tick?.cancel()
        liveEngine?.close()
        liveEngine = null
        LiveCaptionHub.reset()
        if (recorder != null) recorder?.stop()
        recorder = null
        runCatching { projection?.stop() }
        projection = null
        scope.cancel()
        if (!finishing) CaptureHub.publish(CaptureStatus.Idle)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SystemAudioService"
        private const val CHANNEL_ID = "subflow_capture"
        private const val NOTIFICATION_ID = 44
        private const val MIN_CAPTURE_MS = 2_000L
        const val ACTION_STOP = "com.subflow.app.SYSTEM_AUDIO_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, SystemAudioService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, SystemAudioService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
