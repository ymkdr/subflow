package com.subflow.app.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.subflow.app.data.AudioFxSettings
import com.subflow.app.data.DecoderSettings
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import com.subflow.app.data.PlaybackStatsHub
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.subflow.app.MainActivity
import com.subflow.app.R
import com.subflow.app.data.SleepTimerHub

/**
 * SF-B04: the single owner of playback.
 *
 * Before this the ExoPlayer instance lived inside the Compose player screen, so
 * leaving the screen killed the sound and there was no media notification or
 * lock-screen control. The service keeps one player and one MediaSession for the
 * whole app; the player screen connects with a MediaController.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepRunnable = Runnable {
        player?.pause()
        SleepTimerHub.minutes.value = 0
    }

    override fun onCreate() {
        super.onCreate()
        val exoPlayer = ExoPlayer.Builder(
            this,
            SubflowRenderersFactory(
                this,
                AudioFxSettings(this).boostDb,
                AudioFxSettings(this).delayMs,
            )
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(decoderSelector()),
        )
            // Audio focus + "headphones unplugged" are handled by the player and
            // therefore also apply when no activity is alive.
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()
        PlaybackStatsHub.reset()
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializationDurationMs: Long,
            ) {
                PlaybackStatsHub.onDecoder(decoderName)
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long,
            ) {
                PlaybackStatsHub.onDropped(droppedFrames)
            }
        })
        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                PlaybackStatsHub.reset()
            }
        })
        player = exoPlayer

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(openApp)
            .build()

        // Chinese channel name; the default would be "Media playback".
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.playback_channel_name)
                .setNotificationId(NOTIFICATION_ID)
                .build(),
        )
    }

    /**
     * B36: honour the 硬解/软解 choice by reordering the decoder list. Forcing
     * software only applies when the device actually has a software decoder for
     * that mime type; otherwise the default order is kept so playback still works.
     */
    private fun decoderSelector(): MediaCodecSelector = MediaCodecSelector { mimeType, secure, tunneling ->
        val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
        if (DecoderSettings(this).forceSoftware) {
            val software = all.filter { it.softwareOnly }
            if (software.isNotEmpty()) software else all
        } else {
            val hardware = all.filterNot { it.softwareOnly }
            if (hardware.isNotEmpty()) hardware + all.filter { it.softwareOnly } else all
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // PiP menu actions land here (the media notification uses the session).
        when (intent?.action) {
            ACTION_PIP_TOGGLE -> player?.let { if (it.isPlaying) it.pause() else it.play() }
            ACTION_PIP_PREV -> player?.seekToPreviousMediaItem()
            ACTION_PIP_NEXT -> player?.seekToNextMediaItem()
            ACTION_SLEEP_TIMER -> setSleepTimer(
                intent.getIntExtra(EXTRA_SLEEP_MINUTES, 0),
            )
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        if (minutes <= 0) {
            SleepTimerHub.minutes.value = 0
            return
        }
        SleepTimerHub.minutes.value = minutes
        handler.postDelayed(sleepRunnable, minutes * 60_000L)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playing when the task is swiped away only while playback is
        // active; a paused session has no reason to stay in the foreground.
        if (player?.playWhenReady != true) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        handler.removeCallbacks(sleepRunnable)
        SleepTimerHub.minutes.value = 0
        mediaSession?.let { session ->
            player?.release()
            session.release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "subflow_playback"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_PIP_TOGGLE = "com.subflow.app.action.PIP_TOGGLE"
        const val ACTION_PIP_PREV = "com.subflow.app.action.PIP_PREV"
        const val ACTION_PIP_NEXT = "com.subflow.app.action.PIP_NEXT"
        const val ACTION_SLEEP_TIMER = "com.subflow.app.action.SLEEP_TIMER"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"
    }
}
