package com.subflow.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.subflow.app.MainActivity
import com.subflow.app.data.OverlayClockState
import com.subflow.app.data.OverlayConfig
import com.subflow.app.data.OverlayHub
import com.subflow.app.data.LiveCaption
import com.subflow.app.data.LiveCaptionHub
import com.subflow.app.data.OverlayPreferences
import com.subflow.app.data.OverlayStatus
import com.subflow.app.data.OverlaySync
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleProjectStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * SF-403: subtitles floating above OTHER apps.
 *
 * This is deliberately separate from GenerationService: that one is a
 * dataSync/mediaProcessing job that finishes, while this one is an ongoing
 * specialUse window the user can leave on for a whole episode. It must also
 * stay independent of the in-app player (Media3) - the video belongs to
 * another app, so the only timing source is the overlay clock.
 */
class OverlaySubtitleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var tickJob: Job? = null
    private var liveJob: Job? = null

    private var windowManager: WindowManager? = null
    private var root: LinearLayout? = null
    private var subtitleView: TextView? = null
    private var params: WindowManager.LayoutParams? = null

    private var config = OverlayConfig()
    private var cues: List<SubtitleCue> = emptyList()
    private var clock = OverlayClockState()
    private var lastText: String? = null
    private var showing = false
    private var live = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_DELAY -> {
                if (showing && !live) applyDelay(intent.getLongExtra(EXTRA_DELTA_MS, 0L))
                return START_STICKY
            }
            ACTION_SEEK -> {
                if (showing && !live) applySeek(intent.getLongExtra(EXTRA_DELTA_MS, 0L))
                return START_STICKY
            }
            ACTION_TOGGLE -> {
                if (showing && !live) {
                    togglePlayback()
                    return START_STICKY
                }
                if (showing && live) {
                    Toast.makeText(this, "实时字幕不需要暂停", Toast.LENGTH_SHORT).show()
                    return START_STICKY
                }
                // The notification outlived the window (e.g. process restart).
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (!startOrRefresh()) return START_NOT_STICKY
                return START_STICKY
            }
            ACTION_START_LIVE -> {
                if (!startLiveMode()) return START_NOT_STICKY
                return START_STICKY
            }
            else -> {
                // START_STICKY restart with a null intent: rebuild from prefs.
                if (!startOrRefresh()) return START_NOT_STICKY
                return START_STICKY
            }
        }
    }

    private fun startOrRefresh(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "overlay permission missing")
            startInForeground("需要授予“显示在其他应用上层”权限")
            shutdown()
            return false
        }
        if (!reloadProject()) {
            startInForeground("没有可显示的字幕项目，请先生成字幕")
            shutdown()
            return false
        }
        if (!showing) {
            startInForeground("正在显示 " + config.projectName.ifBlank { "字幕" })
            if (!showOverlay()) return false
        } else {
            restartClock()
            applyStyle()
            applyPosition()
            refreshNotification()
        }
        return true
    }

    /**
     * SF-402 live mode: no subtitle project and no clock; the window mirrors
     * LiveCaptionHub (partial + last final) while system audio is captured.
     */
    private fun startLiveMode(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "overlay permission missing for live captions")
            startInForeground("需要授予“显示在其他应用上层”权限")
            shutdown()
            return false
        }
        config = OverlayPreferences(this).load().normalized()
        live = true
        if (showing) detachWindow()
        startInForeground("实时字幕已开启")
        if (!attachWindow()) return false
        startLiveUpdates()
        OverlayHub.publish(OverlayStatus.Showing("实时字幕", paused = false, delayMs = 0L))
        Log.i(TAG, "live overlay shown")
        return true
    }

    private fun startLiveUpdates() {
        liveJob?.cancel()
        liveJob = scope.launch {
            LiveCaptionHub.state.collect { caption -> renderLive(caption) }
        }
    }

    private fun renderLive(caption: LiveCaption) {
        val view = subtitleView ?: return
        val text = caption.partial.ifBlank { caption.finals.lastOrNull() }.orEmpty()
        if (text == lastText) return
        lastText = text
        view.text = text
        view.visibility = if (text.isBlank()) View.INVISIBLE else View.VISIBLE
    }

    private fun detachWindow() {
        liveJob?.cancel()
        liveJob = null
        tickJob?.cancel()
        tickJob = null
        val view = root
        val manager = windowManager
        if (view != null && manager != null) {
            runCatching { manager.removeView(view) }
        }
        root = null
        subtitleView = null
        params = null
        showing = false
        lastText = null
    }

    private fun reloadProject(): Boolean {
        config = OverlayPreferences(this).load().normalized()
        if (config.projectUri.isBlank()) {
            cues = emptyList()
            return false
        }
        cues = SubtitleProjectStore.load(this, config.projectUri)?.cues.orEmpty()
        Log.i(TAG, "project=" + config.projectName + " cues=" + cues.size +
            " y=" + config.yFraction + " x=" + config.xFraction)
        return cues.isNotEmpty()
    }

    // ---------------------------------------------------------------- window

    private fun attachWindow(): Boolean {
        val manager = getSystemService(WindowManager::class.java) ?: return false
        windowManager = manager
        buildViews()
        val screen = screenSize()
        val width = (screen.x * config.widthFraction).toInt().coerceAtLeast(160)
        val layout = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((screen.x - width) * config.xFraction).toInt()
            y = (screen.y * config.yFraction).toInt().coerceIn(0, (screen.y - 1).coerceAtLeast(0))
        }
        params = layout
        val added = runCatching { manager.addView(root, layout) }
        if (added.isFailure) {
            Log.e(TAG, "addView failed", added.exceptionOrNull())
            shutdown()
            return false
        }
        showing = true
        return true
    }

    private fun showOverlay(): Boolean {
        if (!attachWindow()) return false
        restartClock()
        startTicking()
        OverlayHub.publish(OverlayStatus.Showing(config.projectName, paused = false, delayMs = config.delayMs))
        Log.i(TAG, "overlay shown")
        return true
    }

    private fun buildViews() {
        val density = resources.displayMetrics.density
        val padH = (14 * density).toInt()
        val padV = (8 * density).toInt()

        val text = TextView(this).apply {
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(padH, padV, padH, padV)
            visibility = View.INVISIBLE
            isClickable = true
            setOnTouchListener(DragListener())
        }
        subtitleView = text

        // Tapping the subtitle toggles pause/resume; dragging moves the window.
        // Small on-window buttons were dropped on purpose: a floating window is
        // a moving target for the finger, and a miss used to fall through to the
        // video app underneath. Pause/close are also in the notification, which
        // is a stable place to aim at.
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(
                text,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        root = container
        applyStyle()
    }

    private fun applyStyle() {
        val density = resources.displayMetrics.density
        subtitleView?.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, config.fontSizeSp)
            setTextColor(Color.argb((255 * config.textAlpha).toInt().coerceIn(0, 255), 255, 255, 255))
            background = rounded(
                Color.argb((255 * config.backgroundAlpha).toInt().coerceIn(0, 255), 0, 0, 0),
                10f * density,
            )
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
        }
        lastText = null
    }

    private fun applyPosition() {
        val manager = windowManager ?: return
        val view = root ?: return
        val layout = params ?: return
        val screen = screenSize()
        layout.width = (screen.x * config.widthFraction).toInt().coerceAtLeast(160)
        layout.x = ((screen.x - layout.width) * config.xFraction).toInt()
        layout.y = (screen.y * config.yFraction).toInt().coerceIn(0, (screen.y - 1).coerceAtLeast(0))
        runCatching { manager.updateViewLayout(view, layout) }
    }

    private fun rounded(color: Int, radiusPx: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusPx
        }
    }

    private fun screenSize(): Point {
        val manager = windowManager ?: getSystemService(WindowManager::class.java)
        if (manager == null) {
            val metrics = resources.displayMetrics
            return Point(metrics.widthPixels, metrics.heightPixels)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = manager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            @Suppress("DEPRECATION")
            val display = manager.defaultDisplay
            val point = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(point)
            point
        }
    }

    // ---------------------------------------------------------------- state

    private fun restartClock() {
        clock = OverlayClockState(
            positionMs = 0L,
            anchorRealtimeMs = SystemClock.elapsedRealtime(),
            playing = true,
        )
        lastText = null
        publishStatus()
    }

    private fun togglePlayback() {
        val now = SystemClock.elapsedRealtime()
        clock = if (clock.playing) clock.pause(now) else clock.play(now)
        Log.i(TAG, "toggle playing=" + clock.playing + " pos=" + clock.positionAt(now))
        Toast.makeText(
            this,
            if (clock.playing) "字幕已继续" else "字幕已暂停",
            Toast.LENGTH_SHORT,
        ).show()
        lastText = null
        refreshNotification()
        publishStatus()
    }

    private fun publishStatus() {
        OverlayHub.publish(
            OverlayStatus.Showing(
                projectName = config.projectName,
                paused = !clock.playing,
                delayMs = config.delayMs,
            ),
        )
    }

    /** SF-404: nudges the cue offset while the overlay keeps running. */
    private fun applyDelay(deltaMs: Long) {
        if (deltaMs == 0L) return
        config = config.copy(
            delayMs = (config.delayMs + deltaMs).coerceIn(-30_000L, 30_000L),
        )
        OverlayPreferences(this).save(config)
        lastText = null
        publishStatus()
        refreshNotification()
        val seconds = kotlin.math.abs(config.delayMs) / 1000.0
        val direction = if (config.delayMs >= 0) "提前 " else "延后 "
        Toast.makeText(this, "字幕" + direction + seconds + " 秒", Toast.LENGTH_SHORT).show()
    }

    /** SF-404: moves the overlay clock so recorded subtitles can be aligned. */
    private fun applySeek(deltaMs: Long) {
        if (deltaMs == 0L) return
        val now = SystemClock.elapsedRealtime()
        clock = clock.seekTo(clock.positionAt(now) + deltaMs, now)
        lastText = null
        publishStatus()
        val seconds = deltaMs / 1000L
        Toast.makeText(
            this,
            (if (seconds >= 0) "字幕前进 " else "字幕后退 ") + kotlin.math.abs(seconds) + " 秒",
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun startTicking() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                renderFrame()
                delay(FRAME_MS)
            }
        }
    }

    private fun renderFrame() {
        val view = subtitleView ?: return
        val position = clock.positionAt(SystemClock.elapsedRealtime())
        val cue = OverlaySync.cueAt(cues, position, config.delayMs)
        val text = cue?.displayText(config.displayMode).orEmpty()
        if (text == lastText) return
        lastText = text
        view.text = text
        view.visibility = if (text.isBlank()) View.INVISIBLE else View.VISIBLE
    }

    // ---------------------------------------------------------------- touch

    /** Drag the window by its subtitle text; a tap pauses/resumes the clock. */
    private inner class DragListener : View.OnTouchListener {
        private val slop = ViewConfiguration.get(this@OverlaySubtitleService).scaledTouchSlop
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var dragging = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            val layout = params ?: return false
            val manager = windowManager ?: return false
            // Drag the WINDOW, not the child view: passing the window
            // LayoutParams to updateViewLayout(child, ...) crashes the view
            // hierarchy (child would get WindowManager.LayoutParams).
            val container = root ?: return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = layout.x
                    startY = layout.y
                    dragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val screen = screenSize()
                        layout.x = (startX + dx.toInt()).coerceIn(0, (screen.x - layout.width).coerceAtLeast(0))
                        layout.y = (startY + dy.toInt()).coerceIn(0, (screen.y - container.height).coerceAtLeast(0))
                        runCatching { manager.updateViewLayout(container, layout) }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        persistPosition()
                    } else {
                        // Keeps accessibility/lint happy: a tap is still a click.
                        view.performClick()
                        // Live captions have no clock to pause; only drag matters.
                        if (!live) togglePlayback()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) persistPosition()
                    return true
                }
            }
            return false
        }
    }

    private fun persistPosition() {
        val layout = params ?: return
        val screen = screenSize()
        val widthRange = (screen.x - layout.width).coerceAtLeast(1)
        config = config.copy(
            xFraction = (layout.x.toFloat() / widthRange).coerceIn(0f, 1f),
            yFraction = (layout.y.toFloat() / screen.y.coerceAtLeast(1)).coerceIn(0f, 1f),
        )
        Log.i(TAG, "persist y=" + config.yFraction + " x=" + config.xFraction +
            " layout=" + layout.x + "," + layout.y + " screen=" + screen.x + "x" + screen.y)
        OverlayPreferences(this).save(config)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (showing) applyPosition()
    }

    // ----------------------------------------------------------- notification

    private fun startInForeground(text: String) {
        ensureChannel()
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        if (!showing) return
        val text = if (clock.playing) {
            "正在显示 " + config.projectName.ifBlank { "字幕" }
        } else {
            "已暂停 · 点按字幕继续"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 20,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggle = PendingIntent.getService(
            this, 21,
            Intent(this, OverlaySubtitleService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val close = PendingIntent.getService(
            this, 22,
            Intent(this, OverlaySubtitleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val earlier = PendingIntent.getService(
            this, 23,
            Intent(this, OverlaySubtitleService::class.java)
                .setAction(ACTION_DELAY)
                .putExtra(EXTRA_DELTA_MS, 500L),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val later = PendingIntent.getService(
            this, 24,
            Intent(this, OverlaySubtitleService::class.java)
                .setAction(ACTION_DELAY)
                .putExtra(EXTRA_DELTA_MS, -500L),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(if (live) "SubFlow · 实时字幕" else "SubFlow · 悬浮字幕")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
        if (!live) {
            builder
                .addAction(Notification.Action.Builder(null, if (clock.playing) "暂停" else "继续", toggle).build())
                .addAction(Notification.Action.Builder(null, "字幕早 0.5s", earlier).build())
                .addAction(Notification.Action.Builder(null, "字幕晚 0.5s", later).build())
        }
        return builder
            .addAction(Notification.Action.Builder(null, "关闭", close).build())
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "悬浮字幕", NotificationManager.IMPORTANCE_LOW).apply {
                description = "在其他应用上层显示字幕时的常驻通知"
                setShowBadge(false)
            },
        )
    }

    // -------------------------------------------------------------- lifecycle

    private fun shutdown() {
        tickJob?.cancel()
        tickJob = null
        liveJob?.cancel()
        liveJob = null
        live = false
        val view = root
        val manager = windowManager
        if (view != null && manager != null) {
            runCatching { manager.removeView(view) }
        }
        root = null
        subtitleView = null
        params = null
        showing = false
        lastText = null
        OverlayHub.publish(OverlayStatus.Idle)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        tickJob?.cancel()
        liveJob?.cancel()
        handler.removeCallbacksAndMessages(null)
        val view = root
        val manager = windowManager
        if (view != null && manager != null) {
            runCatching { manager.removeView(view) }
        }
        root = null
        scope.cancel()
        OverlayHub.publish(OverlayStatus.Idle)
        super.onDestroy()
    }

    companion object {
        private const val TAG = "OverlaySubtitleService"
        private const val CHANNEL_ID = "subflow_overlay"
        private const val NOTIFICATION_ID = 43
        private const val FRAME_MS = 80L

        const val ACTION_START = "com.subflow.app.OVERLAY_START"
        const val ACTION_START_LIVE = "com.subflow.app.OVERLAY_START_LIVE"
        const val ACTION_STOP = "com.subflow.app.OVERLAY_STOP"
        const val ACTION_TOGGLE = "com.subflow.app.OVERLAY_TOGGLE"
        const val ACTION_DELAY = "com.subflow.app.OVERLAY_DELAY"
        const val ACTION_SEEK = "com.subflow.app.OVERLAY_SEEK"
        const val EXTRA_DELTA_MS = "delta_ms"

        fun start(context: Context) {
            val intent = Intent(context, OverlaySubtitleService::class.java)
                .setAction(ACTION_START)
            context.startForegroundService(intent)
        }

        /** SF-402: shows live captions from LiveCaptionHub, no project needed. */
        fun startLive(context: Context) {
            context.startForegroundService(
                Intent(context, OverlaySubtitleService::class.java).setAction(ACTION_START_LIVE),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlaySubtitleService::class.java))
        }

        /** Moves the overlay timeline; no-op when the overlay is not showing. */
        fun seek(context: Context, deltaMs: Long) {
            context.startService(
                Intent(context, OverlaySubtitleService::class.java)
                    .setAction(ACTION_SEEK)
                    .putExtra(EXTRA_DELTA_MS, deltaMs),
            )
        }

        /** Applies a live offset change; no-op when the overlay is not showing. */
        fun nudgeDelay(context: Context, deltaMs: Long) {
            context.startService(
                Intent(context, OverlaySubtitleService::class.java)
                    .setAction(ACTION_DELAY)
                    .putExtra(EXTRA_DELTA_MS, deltaMs),
            )
        }
    }
}
