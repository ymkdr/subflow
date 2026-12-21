package com.subflow.app.ui

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.app.PendingIntent
import android.app.RemoteAction
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context.AUDIO_SERVICE
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.NumberPicker
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.subflow.app.service.PlaybackService
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.view.LayoutInflater
import android.net.Uri
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.PictureInPicture
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import android.view.WindowManager
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.media3.ui.PlayerView
import com.google.common.util.concurrent.MoreExecutors
import com.subflow.app.R
import com.subflow.app.data.LoadedSubtitle
import com.subflow.app.data.BookmarkStore
import com.subflow.app.data.LocalMedia
import com.subflow.app.data.MediaLibrary
import com.subflow.app.data.PlayerPreferences
import com.subflow.app.data.PlayerStateStore
import com.subflow.app.data.library.LibraryStore
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitleEditStore
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.SubtitleParser
import com.subflow.app.data.SubtitlePosition
import com.subflow.app.data.SleepTimerHub
import com.subflow.app.data.SidecarSubtitles
import com.subflow.app.data.SrtWriter
import com.subflow.app.data.SubtitleRepository
import com.subflow.app.data.SubtitleStyle
import com.subflow.app.data.VideoBookmark
import com.subflow.app.data.library.LibraryPlaylist
import com.subflow.app.ui.components.SectionCard
import com.subflow.app.ui.components.SectionHeading
import com.subflow.app.ui.theme.SubFlowSpacing
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Context.findPlayerActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    videoUri: Uri,
    videoName: String,
    initialCues: List<SubtitleCue> = emptyList(),
    initialSubtitleName: String = "",
    favorites: Set<String> = emptySet(),
    playlists: List<LibraryPlaylist> = emptyList(),
    onToggleFavorite: (String, String) -> Unit = { _, _ -> },
    onAddToPlaylist: (String, String) -> Unit = { _, _ -> },
    onCreatePlaylistAndAdd: (String, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val preferences = remember { PlayerPreferences(context) }
    val stateStore = remember { PlayerStateStore(context) }
    val libraryStore = remember { LibraryStore(context) }
    val activity = remember(context) { context.findPlayerActivity() }
    var style by remember { mutableStateOf(preferences.load(videoUri.toString())) }
    var styleOwner by remember { mutableStateOf(videoUri.toString()) }
    // Current media can change when the user goes to the previous/next file.
    var currentUri by remember { mutableStateOf(videoUri) }
    var currentName by remember { mutableStateOf(videoName) }
    var queue by remember { mutableStateOf<List<LocalMedia>>(emptyList()) }
    var queueIndex by remember { mutableIntStateOf(-1) }
    // Which video the sibling list was loaded for; the player must not start a
    // new item before its queue is known or next/prev would point at old files.
    var queueLoadedFor by remember { mutableStateOf<String?>(null) }
    // SF-B31: selectable embedded tracks.
    var audioGroups by remember { mutableStateOf<List<TrackGroup>>(emptyList()) }
    var audioLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    var audioSelection by remember { mutableIntStateOf(0) }
    var textGroups by remember { mutableStateOf<List<TrackGroup>>(emptyList()) }
    var textLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    var textSelection by remember { mutableIntStateOf(0) }
    var embeddedText by remember { mutableStateOf("") }
    var embeddedSelected by remember { mutableStateOf(false) }
    var pipRatioIndex by remember { mutableIntStateOf(0) }
    var showMore by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var mirrored by remember { mutableStateOf(false) }
    var videoRatio by remember { mutableStateOf<Float?>(null) }
    var videoScale by remember { mutableStateOf(1f) }
    var videoOffsetX by remember { mutableStateOf(0f) }
    var videoOffsetY by remember { mutableStateOf(0f) }
    var zoomMode by remember { mutableStateOf(false) }
    var gestureHint by remember { mutableStateOf<String?>(null) }
    var gestureSeekMs by remember { mutableStateOf<Long?>(null) }
    var boosting by remember { mutableStateOf(false) }
    val audioManager = remember {
        context.getSystemService(AUDIO_SERVICE) as AudioManager
    }
    var backgroundPlayback by remember { mutableStateOf(stateStore.backgroundPlayback) }
    var endAction by remember { mutableIntStateOf(stateStore.endAction) }
    var speed by remember(currentUri) {
        mutableStateOf(stateStore.speed(currentUri.toString()))
    }
    var videoDelayMs by remember(currentUri) {
        mutableIntStateOf(stateStore.subtitleDelayMs(currentUri.toString()))
    }
    var isAudioOnly by remember { mutableStateOf(false) }
    var inPip by remember { mutableStateOf(false) }
    // Keyed by the video: without the key a second video kept the previous
    // subtitles because Compose reused the remembered state.
    val savedProject = remember(currentUri) {
        SubtitleProjectStore.load(context, currentUri.toString())
    }
    val baseCues = if (currentUri == videoUri) initialCues else emptyList()
    var editBase by remember(currentUri) { mutableStateOf(baseCues) }
    var cues by remember(currentUri) {
        mutableStateOf(
            SubtitleEditStore.editedFor(currentUri.toString(), baseCues)
                ?: baseCues.ifEmpty { savedProject?.cues.orEmpty() },
        )
    }
    // The no-subtitle hint is an opening tip, not a permanent banner: show it
    // briefly for each video, then get out of the way of a play-only session.
    var showEmptySubtitleHint by remember(currentUri) { mutableStateOf(true) }
    LaunchedEffect(currentUri, cues.isEmpty()) {
        if (cues.isEmpty()) {
            showEmptySubtitleHint = true
            delay(2_000)
            showEmptySubtitleHint = false
        } else {
            showEmptySubtitleHint = false
        }
    }
    var subtitleName by remember(currentUri) {
        mutableStateOf(
            (if (currentUri == videoUri) initialSubtitleName else "")
                .ifBlank { savedProject?.name.orEmpty() },
        )
    }
    // B06: if the user granted a subtitle folder, auto-load a same-basename
    // .srt/.ass/.vtt from it. MediaStore hides non-media files on Android 13+.
    LaunchedEffect(currentUri, currentName) {
        if (cues.isNotEmpty()) return@LaunchedEffect
        val tree = stateStore.sidecarTreeUri
        if (tree.isBlank()) return@LaunchedEffect
        val found = withContext(Dispatchers.IO) {
            runCatching { SidecarSubtitles.find(context, currentName, tree) }.getOrNull()
        }
        if (found != null) {
            cues = found.cues
            subtitleName = found.name
        }
    }

    var fingerprint by remember(currentUri) { mutableStateOf<String?>(null) }
    var cachedFrame by remember(currentUri) { mutableStateOf<android.graphics.Bitmap?>(null) }

    // B48 "秒开": show the last frame while the decoder warms up.
    LaunchedEffect(currentUri) {
        cachedFrame = withContext(Dispatchers.IO) {
            runCatching { com.subflow.app.data.FrameCache.load(context, currentUri) }.getOrNull()
        }
    }

    // B48: identify the file by content so a renamed/moved copy still finds
    // its project. Runs once per file; a hit also re-saves under the new URI.
    LaunchedEffect(currentUri) {
        val hash = withContext(Dispatchers.IO) {
            runCatching { com.subflow.app.data.MediaFingerprint.compute(context, currentUri) }.getOrNull()
        } ?: return@LaunchedEffect
        fingerprint = hash
        if (cues.isNotEmpty()) return@LaunchedEffect
        val relinked = withContext(Dispatchers.IO) {
            runCatching { com.subflow.app.data.SubtitleProjectStore.findByFingerprint(context, hash) }
                .getOrNull()
        } ?: return@LaunchedEffect
        if (relinked.cues.isEmpty()) return@LaunchedEffect
        cues = relinked.cues
        subtitleName = relinked.name
        snackbar.showSnackbar("已按内容指纹找回这个视频的字幕")
    }

    // Also persists automatic generation and every edit; small JSON, no DB.
    LaunchedEffect(currentUri, cues) {
        if (cues.isNotEmpty()) {
            // Keep a real subtitle file name ("ep01.srt"); library-opened
            // projects pass a generic label, which must not overwrite the name.
            val saveName = subtitleName
                .takeIf { name ->
                    listOf(".srt", ".ass", ".ssa", ".vtt").any { name.lowercase().endsWith(it) }
                }
                ?: currentName
            SubtitleProjectStore.save(
                context,
                currentUri.toString(),
                saveName,
                cues,
                fingerprint = fingerprint,
            )
        }
    }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionAt by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    val sleepMinutes by SleepTimerHub.minutes.collectAsState()
    var showSleepPicker by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var showSeekDialog by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showSavedPicker by remember { mutableStateOf(false) }
    var savedProjects by remember { mutableStateOf<List<com.subflow.app.data.SavedSubtitleProject>>(emptyList()) }
    val decoderSettings = remember { com.subflow.app.data.DecoderSettings(context) }
    var forceSoftware by remember { mutableStateOf(decoderSettings.forceSoftware) }
    var decoderName by remember { mutableStateOf<String?>(null) }
    var droppedFrames by remember { mutableIntStateOf(0) }
    var audioLanguageApplied by remember(currentUri) { mutableStateOf(false) }
    var bookmarks by remember(currentUri) { mutableStateOf<List<VideoBookmark>>(emptyList()) }
    val bookmarkStore = remember { BookmarkStore(context) }
    var immersive by remember { mutableStateOf(false) }
    var audioCover by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var abStart by remember { mutableLongStateOf(-1L) }
    var abEnd by remember { mutableLongStateOf(-1L) }
    var directionLocked by remember { mutableStateOf(false) }
    var queueRepeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var queueShuffle by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var showTranslate by remember { mutableStateOf(false) }
    var exportMode by remember { mutableStateOf(style.displayMode) }
    var showExportMode by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var controlsLocked by remember { mutableStateOf(false) }
    val playerViewHolder = remember { mutableStateOf<PlayerView?>(null) }

    // B04: the player belongs to PlaybackService, not to this screen. The
    // screen borrows a MediaController so the notification, lock screen and
    // PiP menu all drive the same playback, and leaving the screen no longer
    // destroys the sound.
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var controllerFailed by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val future = MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, PlaybackService::class.java)),
        ).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { controller = it }
                    .onFailure { controllerFailed = true }
            },
            MoreExecutors.directExecutor(),
        )
        onDispose { MediaController.releaseFuture(future) }
    }
    val exoPlayer = controller
    if (exoPlayer == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (controllerFailed) {
                Text(
                    "播放服务没能启动，请退出后重进播放页。",
                    color = Color(0xFFD7DCE6),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        }
        return
    }

    // Android 13+ hides the media notification without this permission. The
    // service still plays; this only makes the notification visible.
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            !stateStore.notificationPermissionAsked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            stateStore.notificationPermissionAsked = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    -> "打不开这个文件：可能没有读取权限，或文件已被移动/删除。" +
                        "请回首页用「选择本地视频」重新选一次。"

                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    -> "这台设备没有这个视频的解码器（" + error.errorCodeName + "）。" +
                        "可以换一个 H.264/AAC 的 MP4 再试。"

                    else -> "播放失败（" + error.errorCodeName + "）。可以换一个常见编码的 MP4 再试。"
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                }
                if (playbackState == Player.STATE_ENDED) {
                    runCatching {
                        stateStore.setPosition(currentUri.toString(), 0L)
                        libraryStore.updateHistoryPosition(currentUri.toString(), 0L)
                    }
                    when (endAction) {
                        1 -> if (exoPlayer.hasNextMediaItem()) {
                            exoPlayer.seekToNextMediaItem()
                            exoPlayer.play()
                        }
                        2 -> {
                            exoPlayer.seekTo(0L)
                            exoPlayer.play()
                        }
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // The notification / lock screen can move to the next item.
                if (mediaItem != null) {
                    val nextUri = Uri.parse(mediaItem.mediaId)
                    if (nextUri != currentUri) {
                        currentUri = nextUri
                        currentName = mediaItem.mediaMetadata.title?.toString()
                            ?.takeIf { it.isNotBlank() } ?: currentName
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audio = tracks.groups.filter {
                    it.type == C.TRACK_TYPE_AUDIO && it.isSupported
                }
                audioGroups = audio.map { it.mediaTrackGroup }
                audioLabels = audio.mapIndexed { index, group ->
                    trackLabel(group.getTrackFormat(0), "音轨 " + (index + 1))
                }
                audioSelection = audio.indexOfFirst { it.isSelected }.coerceAtLeast(0)

                val text = tracks.groups.filter {
                    it.type == C.TRACK_TYPE_TEXT && it.isSupported
                }
                textGroups = text.map { it.mediaTrackGroup }
                textLabels = text.mapIndexed { index, group ->
                    trackLabel(group.getTrackFormat(0), "字幕 " + (index + 1))
                }
                textSelection = text.indexOfFirst { it.isSelected } + 1
                embeddedSelected = text.any { it.isSelected }

                // B39: honour "preferred audio language" once per media item.
                if (!audioLanguageApplied && audio.isNotEmpty()) {
                    audioLanguageApplied = true
                    val preferred = com.subflow.app.data.AudioFxSettings(context)
                        .preferredAudioLanguage
                    if (preferred != com.subflow.app.data.AudioFxSettings.LANG_AUTO) {
                        val match = audio.indexOfFirst { group ->
                            group.getTrackFormat(0).language
                                ?.lowercase()
                                ?.startsWith(preferred) == true
                        }
                        if (match >= 0 && !audio[match].isSelected) {
                            runCatching {
                                exoPlayer.trackSelectionParameters = exoPlayer
                                    .trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(
                                        androidx.media3.common.TrackSelectionOverride(
                                            audio[match].mediaTrackGroup,
                                            0,
                                        ),
                                    )
                                    .build()
                            }
                        }
                    }
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                queueRepeatMode = repeatMode
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                queueShuffle = shuffleModeEnabled
            }

            override fun onCues(cueGroup: CueGroup) {
                // Render embedded text tracks through our own overlay: PlayerView's
                // subtitle view would be mirrored together with the video.
                embeddedText = cueGroup.cues
                    .joinToString("\n") { it.text?.toString().orEmpty() }
                    .trim()
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            // Leaving the player must not leave landscape behind; whether the
            // sound keeps playing is decided by the background setting.
            runCatching {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    val playerLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(playerLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                // Pause on leaving unless the user turned background playback on.
                if (!PlayerStateStore(context).backgroundPlayback) {
                    runCatching { exoPlayer.pause() }
                }
            }
        }
        playerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { playerLifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentUri) {
        queueLoadedFor = null
        val siblings = withContext(Dispatchers.IO) {
            runCatching { MediaLibrary.siblings(context, currentUri) }.getOrDefault(emptyList())
        }
        queue = siblings
        queueIndex = siblings.indexOfFirst { it.uri == currentUri }
        queueLoadedFor = currentUri.toString()
    }

    // Play the requested file immediately. The sibling query used to gate this,
    // so a big library meant seconds of black screen before the first frame.
    // Re-entering the same item must also recover from IDLE (stop() on back
    // leaves the media item in place) instead of waiting for a manual tap.
    // Some controllers connect with playWhenReady=true but stay stuck in
    // BUFFERING/IDLE with position 0; one delayed retry avoids the old "tap
    // pause, then play" workaround. It does not touch a video already playing.
    LaunchedEffect(exoPlayer, currentUri) {
        delay(900)
        if (!exoPlayer.isPlaying &&
            exoPlayer.currentPosition == 0L &&
            exoPlayer.playbackState != Player.STATE_ENDED
        ) {
            runCatching {
                exoPlayer.prepare()
                exoPlayer.play()
            }
        }
    }

    LaunchedEffect(exoPlayer, currentUri) {
        if (exoPlayer.currentMediaItem?.mediaId == currentUri.toString()) {
            when (exoPlayer.playbackState) {
                Player.STATE_IDLE -> {
                    runCatching {
                        val resume = stateStore.position(currentUri.toString())
                        if (exoPlayer.currentPosition == 0L && resume > 5_000L) {
                            exoPlayer.seekTo(resume)
                        }
                        exoPlayer.prepare()
                        exoPlayer.play()
                    }
                }
                Player.STATE_ENDED -> {
                    exoPlayer.seekToDefaultPosition()
                    exoPlayer.play()
                }
                else -> {
                    val resume = stateStore.position(currentUri.toString())
                    if (exoPlayer.currentPosition == 0L && resume > 5_000L) {
                        exoPlayer.seekTo(resume)
                    }
                    if (!exoPlayer.playWhenReady) exoPlayer.play()
                }
            }
            return@LaunchedEffect
        }
        runCatching {
            val resume = stateStore.position(currentUri.toString())
                .takeIf { it > 5_000L } ?: 0L
            exoPlayer.setMediaItem(
                playbackMediaItem(currentUri, currentName),
                resume,
            )
            exoPlayer.prepare()
            exoPlayer.play()
        }
    }

    // Add the sibling queue once known, so notification/PiP next-prev and the
    // "play next episode" end action work. This used to be skipped when the
    // player was already past 2s (i.e. every resume), which left 下一集 and the
    // notification buttons doing nothing. Keep the playback position and the
    // play/pause state so attaching late does not restart the video.
    LaunchedEffect(exoPlayer, queueLoadedFor, queue, currentUri) {
        if (queueLoadedFor != currentUri.toString()) return@LaunchedEffect
        if (queue.size < 2 || exoPlayer.mediaItemCount > 1) return@LaunchedEffect
        val index = queue.indexOfFirst { it.uri == currentUri }
        if (index < 0) return@LaunchedEffect
        val items = queue.map { playbackMediaItem(it.uri, it.name) }
        val resumeAt = exoPlayer.currentPosition
        val wasPlaying = exoPlayer.playWhenReady
        runCatching {
            exoPlayer.setMediaItems(items, index, resumeAt)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = wasPlaying
        }
    }

    // Keep a resume point for every video, including playlist transitions.
    // SharedPreferences is cheap; the history JSON is only written every 10 s.
    LaunchedEffect(exoPlayer, currentUri) {
        var tick = 0
        while (true) {
            delay(2_000)
            tick++
            val at = exoPlayer.currentPosition
            if (at > 0L && exoPlayer.playbackState != Player.STATE_ENDED) {
                stateStore.setPosition(currentUri.toString(), at)
                if (tick % 5 == 0) {
                    libraryStore.updateHistoryPosition(currentUri.toString(), at)
                }
            }
        }
    }

    LaunchedEffect(exoPlayer) {
        queueRepeatMode = exoPlayer.repeatMode
        queueShuffle = exoPlayer.shuffleModeEnabled
    }

    LaunchedEffect(exoPlayer, speed) {
        exoPlayer.setPlaybackSpeed(speed)
        stateStore.setSpeed(currentUri.toString(), speed)
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition
            decoderName = com.subflow.app.data.PlaybackStatsHub.decoderName
            droppedFrames = com.subflow.app.data.PlaybackStatsHub.droppedFrames
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            if (abStart >= 0 && abEnd > abStart && positionMs >= abEnd) {
                exoPlayer.seekTo(abStart)
                positionMs = abStart
            }
            // Do not use videoSize here: with a MediaController it stays 0 until
            // the first frame, which made every video flash the audio placeholder
            // (and the first video sit on a black screen). Track types are the
            // reliable signal; until tracks are known, assume video.
            val tracks = exoPlayer.currentTracks
            val hasVideoTrack = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
            isAudioOnly = durationMs > 0L && tracks.groups.isNotEmpty() && !hasVideoTrack
            val nowPip = activity?.isInPictureInPictureMode == true
            if (nowPip != inPip) {
                inPip = nowPip
            }
            delay(80)
        }
    }

    // Each video keeps its own subtitle style; switching episodes reloads it.
    LaunchedEffect(currentUri) {
        styleOwner = currentUri.toString()
        style = preferences.load(styleOwner)
    }

    // Dragging updates style every frame; debounce the SharedPreferences write
    // so the gesture stays smooth instead of doing disk I/O per pixel.
    LaunchedEffect(style, currentUri) {
        delay(220)
        if (styleOwner == currentUri.toString()) {
            preferences.save(style, styleOwner)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, interactionAt) {
        if (!controlsVisible || !isPlaying) return@LaunchedEffect
        delay(3_500)
        controlsVisible = false
    }

    LaunchedEffect(currentUri) {
        bookmarks = bookmarkStore.list(currentUri.toString())
    }

    LaunchedEffect(isAudioOnly, currentUri) {
        audioCover = if (isAudioOnly) {
            withContext(Dispatchers.IO) {
                runCatching {
                    com.subflow.app.data.AudioCoverCache.load(context, currentUri)?.asImageBitmap()
                }.getOrNull()
            }
        } else {
            null
        }
    }

    LaunchedEffect(immersive, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (immersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                val window = activity?.window ?: return@onDispose
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    fun shareSubtitles() {
        if (cues.isEmpty()) return
        runCatching {
            val dir = File(context.cacheDir, "subs").apply { mkdirs() }
            val name = SrtWriter.suggestedName(currentName, exportMode)
            val file = File(dir, name)
            file.outputStream().use { SrtWriter.write(cues, it, exportMode) }
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-subrip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "分享字幕"))
        }.onFailure {
            scope.launch { snackbar.showSnackbar("分享失败：" + (it.message ?: "未知错误")) }
        }
    }

    fun leavePlayer() {
        // B48 "秒开": keep the current frame for the next open before the
        // surface goes away.
        runCatching {
            val texture = findTextureView(playerViewHolder.value)
            val bitmap = texture?.bitmap
            if (bitmap != null) {
                com.subflow.app.data.FrameCache.save(context, currentUri, bitmap)
            }
        }
        // Persist the resume point before the service releases the item.
        runCatching {
            val at = exoPlayer.currentPosition
            if (at > 0L) {
                stateStore.setPosition(currentUri.toString(), at)
                libraryStore.updateHistoryPosition(currentUri.toString(), at)
            }
        }
        // Stop only after the resume point is written; stop() resets position.
        runCatching { exoPlayer.stop() }
        // Restore the shell orientation before navigating; doing it only in
        // onDispose showed a frame of landscape Home before it rotated back.
        runCatching {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onBack()
    }

    BackHandler {
        // leavePlayer() saves the resume point, then stops the decoder.
        leavePlayer()
    }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            scope.launch {
                SubtitleRepository.load(context, uri)
                    .onSuccess { loaded: LoadedSubtitle ->
                        cues = loaded.cues
                        editBase = loaded.cues
                        SubtitleEditStore.clear(currentUri.toString())
                        subtitleName = loaded.name
                        snackbar.showSnackbar("已加载 " + loaded.cues.size + " 条字幕")
                    }
                    .onFailure { throwable ->
                        snackbar.showSnackbar(throwable.message ?: "字幕加载失败")
                    }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        if (uri != null && cues.isNotEmpty()) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            SrtWriter.write(cues, output, exportMode)
                        } ?: error("无法写入文件")
                    }
                }.onSuccess {
                    snackbar.showSnackbar("字幕已导出")
                }.onFailure { throwable ->
                    snackbar.showSnackbar(throwable.message ?: "导出失败")
                }
            }
        }
    }

    val lookupPosition = positionMs + style.offsetMs + videoDelayMs
    val showControls = controlsVisible && !inPip && !controlsLocked
    val hasPrev = queueIndex > 0
    val hasNext = queueIndex >= 0 && queueIndex < queue.lastIndex
    val progressFraction =
        if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    fun toggleOrientation() {
        val current = activity ?: return
        current.requestedOrientation =
            if (current.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
    }

    fun setScreenBrightness(value: Float) {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply {
            screenBrightness = value.coerceIn(0.05f, 1f)
        }
    }

    // B04: PiP's own menu is drawn by the system. Declaring remote actions is
    // the only way to get previous / play-pause / next inside that menu; they
    // are PendingIntents to PlaybackService, the owner of the player.
    fun buildPipParams(): PictureInPictureParams {
        val ratios = listOf(Rational(16, 9), Rational(4, 3), Rational(1, 1))
        fun action(iconRes: Int, label: String, serviceAction: String, requestCode: Int): RemoteAction =
            RemoteAction(
                Icon.createWithResource(context, iconRes),
                label,
                label,
                PendingIntent.getService(
                    context,
                    requestCode,
                    Intent(context, PlaybackService::class.java).setAction(serviceAction),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )

        val actions = mutableListOf<RemoteAction>()
        if (hasPrev) {
            actions += action(
                android.R.drawable.ic_media_previous,
                "上一集",
                PlaybackService.ACTION_PIP_PREV,
                11,
            )
        }
        actions += action(
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (isPlaying) "暂停" else "播放",
            PlaybackService.ACTION_PIP_TOGGLE,
            12,
        )
        if (hasNext) {
            actions += action(
                android.R.drawable.ic_media_next,
                "下一集",
                PlaybackService.ACTION_PIP_NEXT,
                13,
            )
        }
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratios[pipRatioIndex.coerceIn(0, 2)])
            .setActions(actions)
            .build()
    }

    LaunchedEffect(inPip, isPlaying, hasPrev, hasNext, pipRatioIndex) {
        if (inPip) runCatching { activity?.setPictureInPictureParams(buildPipParams()) }
    }

    fun captureFrame() {
        val texture = playerViewHolder.value?.videoSurfaceView as? android.view.TextureView
        val frame = runCatching { texture?.bitmap }.getOrNull()
        if (frame == null) {
            scope.launch { snackbar.showSnackbar("当前画面还没准备好，先播放一下再截图") }
            return
        }
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                saveScreenshotToGallery(context, frame, mirrored)
            }
            frame.recycle()
            snackbar.showSnackbar(if (saved) "已保存到相册 Pictures/SubFlow" else "截图保存失败")
        }
    }

    fun applySleepTimer(minutes: Int) {
        runCatching {
            context.startService(
                Intent(context, PlaybackService::class.java)
                    .setAction(PlaybackService.ACTION_SLEEP_TIMER)
                    .putExtra(PlaybackService.EXTRA_SLEEP_MINUTES, minutes),
            )
        }
    }

    fun ensureQueuePlaylist() {
        if (queue.isEmpty() || exoPlayer.mediaItemCount == queue.size) return
        val index = queue.indexOfFirst { it.uri == currentUri }.coerceAtLeast(0)
        runCatching {
            exoPlayer.setMediaItems(
                queue.map { playbackMediaItem(it.uri, it.name) },
                index,
                exoPlayer.currentPosition,
            )
            exoPlayer.prepare()
        }
    }

    fun playQueueIndex(index: Int) {
        if (index !in queue.indices) return
        ensureQueuePlaylist()
        runCatching {
            exoPlayer.seekToDefaultPosition(index)
            exoPlayer.play()
        }
        controlsVisible = true
        interactionAt++
    }

    fun changePlaybackMode(mode: Int) {
        runCatching {
            when (mode) {
                1 -> {
                    exoPlayer.shuffleModeEnabled = true
                    exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
                }
                2 -> {
                    exoPlayer.shuffleModeEnabled = false
                    exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
                }
                else -> {
                    exoPlayer.shuffleModeEnabled = false
                    exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
                }
            }
        }
    }

    fun seekBy(deltaMs: Long) {
        val max = durationMs.coerceAtLeast(0L)
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, max)
        exoPlayer.seekTo(target)
        positionMs = target
        interactionAt++
    }

    fun seekCue(delta: Int) {
        if (cues.isEmpty()) return
        val at = positionMs + style.offsetMs + videoDelayMs
        val idx = cues.indexOfLast { it.startMs <= at }
        val target = when {
            idx < 0 && delta < 0 -> return
            idx < 0 -> 0
            else -> (idx + delta).coerceIn(0, cues.lastIndex)
        }
        val ms = cues[target].startMs
        exoPlayer.seekTo(ms)
        positionMs = ms
        interactionAt++
    }

    fun setDirectionLock(locked: Boolean) {
        directionLocked = locked
        runCatching {
            activity?.requestedOrientation = if (locked) {
                ActivityInfo.SCREEN_ORIENTATION_LOCKED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    fun applyAudioSelection(index: Int) {
        val group = audioGroups.getOrNull(index) ?: return
        val params = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .setOverrideForType(TrackSelectionOverride(group, 0))
            .build()
        runCatching { exoPlayer.trackSelectionParameters = params }
    }

    fun cycleAudio() {
        if (audioGroups.size < 2) return
        applyAudioSelection((audioSelection + 1) % audioGroups.size)
    }

    fun applyTextSelection(selection: Int) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (selection <= 0) {
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            val group = textGroups.getOrNull(selection - 1) ?: return
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(TrackSelectionOverride(group, 0))
        }
        runCatching { exoPlayer.trackSelectionParameters = builder.build() }
    }

    fun cycleText() {
        val options = textGroups.size + 1
        if (options < 2) return
        applyTextSelection((textSelection + 1) % options)
    }

    val trackUi = TrackUi(
        audioLabels = audioLabels,
        audioSelection = audioSelection,
        onCycleAudio = ::cycleAudio,
        textLabels = textLabels,
        textSelection = textSelection,
        onCycleText = ::cycleText,
        onScreenshot = ::captureFrame,
        canScreenshot = !isAudioOnly,
        sleepMinutes = sleepMinutes,
        onSleepTimer = { showSleepPicker = true },
        endAction = endAction,
        onCycleEndAction = {
            endAction = (endAction + 1) % 3
            stateStore.endAction = endAction
        },
        onSeek = { showSeekDialog = true },
        directionLocked = directionLocked,
        onDirectionLock = { setDirectionLock(it) },
        bookmarkCount = bookmarks.size,
        onBookmarks = { showBookmarks = true },
        immersive = immersive,
        onImmersiveChange = { immersive = it },
        onShare = { shareSubtitles() },
        onPickSaved = { showSavedPicker = true },
    )

    val currentCue = remember(cues, lookupPosition) {
        SubtitleParser.findCue(cues, lookupPosition)
    }
    val overlayCue = if (embeddedSelected) {
        embeddedText.takeIf { it.isNotBlank() }?.let { SubtitleCue(0L, Long.MAX_VALUE, it) }
    } else {
        currentCue
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                // Inflated from XML because the surface type (TextureView) is a
                // constructor attribute; a SurfaceView ignores the mirror
                // transform below, which is why the old "镜像" toggle did nothing.
                val view = LayoutInflater.from(ctx)
                    .inflate(R.layout.player_view, null) as PlayerView
                playerViewHolder.value = view
                view.apply {
                    player = exoPlayer
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    // Embedded subtitles are drawn by SubtitleOverlay (not
                    // mirrored); hide the PlayerView copy to avoid doubles.
                    subtitleView?.visibility = android.view.View.GONE
                }
            },
            update = {
                it.player = exoPlayer
                it.resizeMode = resizeMode
            },
            modifier = Modifier.align(Alignment.Center).then(
                if (videoRatio == null) {
                    Modifier.fillMaxSize()
                } else if (isLandscape) {
                    Modifier.fillMaxHeight().aspectRatio(videoRatio!!)
                } else {
                    Modifier.fillMaxWidth().aspectRatio(videoRatio!!)
                },
            )
                .graphicsLayer(
                    translationX = videoOffsetX,
                    translationY = videoOffsetY,
                    scaleX = (if (mirrored) -1f else 1f) * videoScale,
                    scaleY = videoScale,
                ),
        )

        // B48 "秒开": the cached last frame covers the black gap until the
        // first decoded frame arrives (videoSize is 0 before that).
        val cached = cachedFrame
        if (!isAudioOnly && cached != null && exoPlayer.videoSize.width == 0) {
            Image(
                bitmap = cached.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isAudioOnly) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val cover = audioCover
                if (cover != null) {
                    Image(
                        bitmap = cover,
                        contentDescription = "音频封面",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                } else {
                    Icon(
                        Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = Color(0xFF8AB4FF),
                        modifier = Modifier.size(72.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    videoName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
                Text(
                    "音频播放",
                    color = Color(0xFFC7CEDA),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        SubtitleOverlay(
            cue = overlayCue,
            style = style,
            modifier = Modifier
                .align(
                    if (style.position == SubtitlePosition.TOP) Alignment.TopCenter else Alignment.BottomCenter,
                )
                .zIndex(2f)
                .offset(
                    x = (configuration.screenWidthDp * style.offsetX).dp,
                    y = (configuration.screenHeightDp * style.offsetY).dp,
                )
                .graphicsLayer {
                    scaleX = style.scale
                    scaleY = style.scale
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextX = (style.offsetX + pan.x / screenWidthPx)
                            .coerceIn(-0.35f, 0.35f)
                        val nextY = (style.offsetY + pan.y / screenHeightPx)
                            .coerceIn(-0.28f, 0.30f)
                        style = style.copy(
                            offsetX = nextX,
                            offsetY = nextY,
                            scale = style.scale * zoom,
                        ).sanitized()
                    }
                }
                .padding(
                    top = if (style.position == SubtitlePosition.TOP) 92.dp else 0.dp,
                    bottom = if (style.position == SubtitlePosition.BOTTOM) 190.dp else 0.dp,
                ),
        )

        val error = playbackError
        if (error != null) {
            Text(
                text = "播放失败：" + error,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .padding(bottom = 220.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                color = Color(0xFFFFB4AB),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        if (cues.isEmpty() && showEmptySubtitleHint) {
            Text(
                text = "未加载字幕 · 点击右上角字幕图标导入 SRT",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 92.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = Color(0xFFD7DCE6),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Tap anywhere to show/hide the control cluster (Bilibili-style).
        if (!inPip && !controlsLocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            controlsVisible = !controlsVisible
                            if (controlsVisible) interactionAt++
                        },
                        onDoubleTap = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            controlsVisible = true
                            interactionAt++
                        },
                        onLongPress = {
                            boosting = true
                            exoPlayer.setPlaybackSpeed(3f)
                            gestureHint = "3× 快进"
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (boosting) {
                                boosting = false
                                exoPlayer.setPlaybackSpeed(speed)
                                gestureHint = null
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    var startPosition = 0L
                    var startVolume = 0
                    var maxVolume = 1
                    var startBrightness = 0.5f
                    var side = false
                    var totalDx = 0f
                    var totalDy = 0f
                    var axis = 0 // 0 undecided, 1 seek, 2 volume, 3 brightness
                    detectDragGestures(
                        onDragStart = { offset ->
                            startPosition = exoPlayer.currentPosition
                            startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                .coerceAtLeast(1)
                            startBrightness = activity?.window?.attributes?.screenBrightness
                                ?.takeIf { it > 0f } ?: 0.5f
                            side = offset.x > size.width / 2f
                            totalDx = 0f
                            totalDy = 0f
                            axis = 0
                        },
                        onDrag = { change, dragAmount ->
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y
                            if (axis == 0 &&
                                (kotlin.math.abs(totalDx) > 12f || kotlin.math.abs(totalDy) > 12f)
                            ) {
                                axis = if (kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy)) {
                                    1
                                } else if (side) {
                                    2
                                } else {
                                    3
                                }
                            }
                            when (axis) {
                                1 -> {
                                    val delta = (totalDx / size.width) * durationMs
                                    val target = (startPosition + delta.toLong())
                                        .coerceIn(0L, durationMs.coerceAtLeast(0L))
                                    gestureSeekMs = target
                                    gestureHint = formatPlayerTime(target) + " / " +
                                        formatPlayerTime(durationMs)
                                }
                                2 -> {
                                    val next = (startVolume - (totalDy / size.height) * maxVolume)
                                        .toInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC, next, 0,
                                    )
                                    gestureHint = "音量 " + (next * 100 / maxVolume) + "%"
                                }
                                3 -> {
                                    val next = (startBrightness - totalDy / size.height)
                                        .coerceIn(0.05f, 1f)
                                    setScreenBrightness(next)
                                    gestureHint = "亮度 " + (next * 100).toInt() + "%"
                                }
                            }
                            if (axis != 0) change.consume()
                        },
                        onDragEnd = {
                            if (axis == 1) {
                                gestureSeekMs?.let { exoPlayer.seekTo(it) }
                                positionMs = exoPlayer.currentPosition
                            }
                            axis = 0
                            gestureSeekMs = null
                            gestureHint = null
                        },
                        onDragCancel = {
                            axis = 0
                            gestureSeekMs = null
                            gestureHint = null
                        },
                    )
                },
        )
        }

        // Playback queue: bottom-right hamburger, same panel style as "more".
        if (showControls && !inPip && !controlsLocked) {
            IconButton(
                onClick = {
                    showQueue = true
                    controlsVisible = true
                    interactionAt++
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(
                        end = 10.dp,
                        bottom = if (isLandscape) 88.dp else 176.dp,
                    )
                    .background(Color.Black.copy(alpha = 0.32f), CircleShape),
            ) {
                Icon(
                    Icons.Filled.Menu,
                    contentDescription = "播放队列",
                    tint = Color.White,
                )
            }
        }

        // A small lock on the middle of the right edge. It is visible with the
        // controls and stays visible while locked, in both orientations.
        if (!inPip && (showControls || controlsLocked)) {
            IconButton(
                onClick = {
                    if (controlsLocked) {
                        controlsLocked = false
                        controlsVisible = true
                    } else {
                        controlsLocked = true
                        controlsVisible = false
                    }
                    interactionAt++
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 28.dp)
                    .background(Color.Black.copy(alpha = 0.28f), CircleShape),
            ) {
                Icon(
                    if (controlsLocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = if (controlsLocked) "解锁触控" else "锁定触控",
                    tint = Color.White,
                )
            }
        }

        gestureHint?.let { hint ->
            // Plain text with a soft shadow: no black box blocking subtitles.
            Text(
                hint,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall.copy(
                    shadow = Shadow(Color.Black, blurRadius = 12f),
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 96.dp),
            )
        }

        if (showControls) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                exoPlayer.pause()
                leavePlayer()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = currentName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleName.isNotBlank()) {
                    Text(
                        text = subtitleName + " · " + cues.size + " 条",
                        color = Color(0xFFC7CEDA),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { subtitlePicker.launch(arrayOf("*/*")) }) {
                Icon(Icons.Filled.Subtitles, contentDescription = "导入字幕", tint = Color.White)
            }
            IconButton(onClick = { toggleOrientation() }) {
                Icon(Icons.Filled.ScreenRotation, contentDescription = "横屏/竖屏", tint = Color.White)
            }
            IconButton(
                onClick = {
                    runCatching { activity?.enterPictureInPictureMode(buildPipParams()) }
                },
            ) {
                Icon(Icons.Filled.PictureInPicture, contentDescription = "画中画", tint = Color.White)
            }
            IconButton(onClick = {
                zoomMode = true
                controlsVisible = true
            }) {
                Icon(Icons.Filled.ZoomIn, contentDescription = "画面缩放", tint = Color.White)
            }
            IconButton(onClick = { showMore = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "更多", tint = Color.White)
            }
        }
        }

        if (durationMs > 0L) {
            if (showControls) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                            ),
                        )
                        .then(if (isLandscape) Modifier else Modifier.navigationBarsPadding())
                        .padding(horizontal = if (isLandscape) 10.dp else 18.dp)
                        .padding(bottom = if (isLandscape) 0.dp else 10.dp),
                ) {
                    val shown = (seekPreview ?: positionMs).coerceIn(0L, durationMs)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000).coerceAtLeast(0L))
                            positionMs = exoPlayer.currentPosition
                            controlsVisible = true
                            interactionAt++
                        }) {
                            Icon(Icons.Filled.Replay10, contentDescription = "后退 10 秒", tint = Color.White)
                        }
                        IconButton(onClick = {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            controlsVisible = true
                            interactionAt++
                        }) {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = {
                            exoPlayer.seekTo(
                                (exoPlayer.currentPosition + 10_000).coerceAtMost(durationMs),
                            )
                            positionMs = exoPlayer.currentPosition
                            controlsVisible = true
                            interactionAt++
                        }) {
                            Icon(Icons.Filled.Forward10, contentDescription = "前进 10 秒", tint = Color.White)
                        }

                    }
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                formatPlayerTime(shown),
                                color = Color(0xFFD7DCE6),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Slider(
                                value = shown.toFloat(),
                                onValueChange = {
                                    seekPreview = it.toLong()
                                    controlsVisible = true
                                    interactionAt++
                                },
                                onValueChangeFinished = {
                                    seekPreview?.let { exoPlayer.seekTo(it) }
                                    seekPreview = null
                                    interactionAt++
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatPlayerTime(durationMs),
                                color = Color(0xFFD7DCE6),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    } else {
                        Slider(
                            value = shown.toFloat(),
                            onValueChange = {
                                seekPreview = it.toLong()
                                controlsVisible = true
                                interactionAt++
                            },
                            onValueChangeFinished = {
                                seekPreview?.let { exoPlayer.seekTo(it) }
                                seekPreview = null
                                interactionAt++
                            },
                            valueRange = 0f..durationMs.toFloat(),
                        )
                    }
                    if (!isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                formatPlayerTime(shown),
                                color = Color(0xFFD7DCE6),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            TextButton(onClick = { showSpeed = true }) {
                                Text(
                                    String.format(java.util.Locale.US, "%.2f", speed)
                                        .trimEnd('0').trimEnd('.') + "×",
                                    color = Color(0xFFD7DCE6),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            Text(
                                formatPlayerTime(durationMs),
                                color = Color(0xFFD7DCE6),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            } else if (!inPip) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(
                                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f),
                            )
                            .height(2.dp)
                            .background(Color(0xFF8AB4FF)),
                    )
                }
            }
        }

        if (inPip) {
            // PiP keeps a thin progress bar pinned to the bottom (display only).
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .height(3.dp)
                        .background(Color(0xFF8AB4FF)),
                )
            }

        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 140.dp),
        )
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("播放速度") },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { option ->
                        TextButton(
                            onClick = {
                                speed = option
                                showSpeed = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                (if (option == 1f) "1.0" else option.toString()) + "×" +
                                    if (speed == option) "（当前）" else "",
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("取消") } },
        )
    }

    if (showMore) {
        if (isLandscape) {
            PlayerMorePanel(
                speed = speed,
                onSpeedChange = { speed = it },
                tracks = trackUi,
                videoDelayMs = videoDelayMs,
                onVideoDelayChange = {
                    videoDelayMs = it
                    stateStore.setSubtitleDelayMs(currentUri.toString(), it)
                },
                resizeMode = resizeMode,
                onResizeModeChange = { resizeMode = it },
                mirrored = mirrored,
                onMirroredChange = { mirrored = it },
                videoScale = videoScale,
                onAdjustVideo = { zoomMode = true },
                onCycleScale = {
                    val steps = listOf(1f, 1.25f, 1.5f, 2f)
                    val idx = steps.indexOfFirst { it >= videoScale - 0.01f }
                    videoScale = steps[(idx + 1) % steps.size]
                },
                videoRatio = videoRatio,
                onCycleVideoRatio = {
                    videoRatio = when (videoRatio) {
                        null -> 16f / 9f
                        16f / 9f -> 4f / 3f
                        else -> null
                    }
                },
                onPrevCue = { seekCue(-1) },
                onNextCue = { seekCue(1) },
                onStats = { showStats = true },
                pipRatioIndex = pipRatioIndex,
                onPipRatioChange = { pipRatioIndex = it },
                hasSubtitles = cues.isNotEmpty(),
                onOpenStyle = { showMore = false; showSettings = true },
                onTranslate = { showMore = false; showTranslate = true },
                onExport = { showMore = false; showExportMode = true },
                backgroundPlayback = backgroundPlayback,
                onBackgroundChange = {
                    backgroundPlayback = it
                    stateStore.backgroundPlayback = it
                },
                onDismiss = { showMore = false },
            )
        } else {
        PlayerMoreSheet(
            speed = speed,
            onSpeedChange = { speed = it },
            tracks = trackUi,
            videoDelayMs = videoDelayMs,
            onVideoDelayChange = {
                videoDelayMs = it
                stateStore.setSubtitleDelayMs(currentUri.toString(), it)
            },
            resizeMode = resizeMode,
            onResizeModeChange = { resizeMode = it },
            mirrored = mirrored,
            onMirroredChange = { mirrored = it },
            videoScale = videoScale,
            onAdjustVideo = { zoomMode = true },
            onCycleScale = {
                val steps = listOf(1f, 1.25f, 1.5f, 2f)
                val idx = steps.indexOfFirst { it >= videoScale - 0.01f }
                videoScale = steps[(idx + 1) % steps.size]
            },
            videoRatio = videoRatio,
            onCycleVideoRatio = {
                videoRatio = when (videoRatio) {
                    null -> 16f / 9f
                    16f / 9f -> 4f / 3f
                    else -> null
                }
            },
            onPrevCue = { seekCue(-1) },
            onNextCue = { seekCue(1) },
            onStats = { showStats = true },
            pipRatioIndex = pipRatioIndex,
            onPipRatioChange = { pipRatioIndex = it },
            hasSubtitles = cues.isNotEmpty(),
            onOpenStyle = {
                showMore = false
                showSettings = true
            },
            onTranslate = {
                showMore = false
                showTranslate = true
            },
            onExport = {
                showMore = false
                showExportMode = true
            },
            backgroundPlayback = backgroundPlayback,
            onBackgroundChange = {
                backgroundPlayback = it
                stateStore.backgroundPlayback = it
            },
            onDismiss = { showMore = false },
        )
        }
    }

    if (showQueue) {
        if (isLandscape) {
            PlayerQueuePanel(
                queue = queue,
                queueIndex = queueIndex,
                isFavorite = favorites.contains(currentUri.toString()),
                repeatMode = queueRepeatMode,
                shuffleEnabled = queueShuffle,
                onPlayIndex = ::playQueueIndex,
                onPrev = { if (queueIndex > 0) playQueueIndex(queueIndex - 1) },
                onNext = {
                    if (queueIndex >= 0 && queueIndex < queue.lastIndex) {
                        playQueueIndex(queueIndex + 1)
                    }
                },
                onToggleFavorite = {
                    onToggleFavorite(currentUri.toString(), currentName)
                },
                onMode = ::changePlaybackMode,
                onAddToPlaylist = { showPlaylistPicker = true },
                onDismiss = { showQueue = false },
            )
        } else {
            PlayerQueueSheet(
                queue = queue,
                queueIndex = queueIndex,
                isFavorite = favorites.contains(currentUri.toString()),
                repeatMode = queueRepeatMode,
                shuffleEnabled = queueShuffle,
                onPlayIndex = ::playQueueIndex,
                onPrev = { if (queueIndex > 0) playQueueIndex(queueIndex - 1) },
                onNext = {
                    if (queueIndex >= 0 && queueIndex < queue.lastIndex) {
                        playQueueIndex(queueIndex + 1)
                    }
                },
                onToggleFavorite = {
                    onToggleFavorite(currentUri.toString(), currentName)
                },
                onMode = ::changePlaybackMode,
                onAddToPlaylist = { showPlaylistPicker = true },
                onDismiss = { showQueue = false },
            )
        }
    }

    if (showPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("加入播放列表") },
            text = {
                Column {
                    if (playlists.isEmpty()) {
                        Text(
                            "还没有播放列表，可以在下面直接新建。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    playlists.forEach { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddToPlaylist(playlist.id, currentUri.toString())
                                    showPlaylistPicker = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                playlist.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                playlist.uris.size.toString() + " 个",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        label = { Text("新建播放列表") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        enabled = newPlaylistName.isNotBlank(),
                        onClick = {
                            onCreatePlaylistAndAdd(
                                newPlaylistName.trim(),
                                currentUri.toString(),
                            )
                            newPlaylistName = ""
                            showPlaylistPicker = false
                        },
                    ) { Text("新建并加入") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text("关闭") }
            },
        )
    }

    if (showSettings) {
        if (isLandscape) {
            SettingsPanel(
                style = style,
                onStyleChange = { style = it },
                onEdit = {
                    showSettings = false
                    exoPlayer.pause()
                    positionMs = exoPlayer.currentPosition
                    showEditor = true
                },
                onDismiss = { showSettings = false },
            )
        } else {
        SettingsSheet(
            style = style,
            onStyleChange = { style = it },
            onEdit = {
                showSettings = false
                exoPlayer.pause()
                positionMs = exoPlayer.currentPosition
                showEditor = true
            },
            onDismiss = { showSettings = false },
        )
        }
    }

    if (showEditor) {
        SubtitleEditorSheet(
            cues = cues,
            positionMs = positionMs,
            initialMode = style.displayMode,
            onCuesChange = { edited ->
                cues = edited
                SubtitleEditStore.save(currentUri.toString(), editBase, edited)
            },
            onDismiss = { showEditor = false },
        )
    }

    if (showSavedPicker) {
        LaunchedEffect(Unit) {
            savedProjects = withContext(Dispatchers.IO) {
                SubtitleProjectStore.list(context)
            }
        }
        AlertDialog(
            onDismissRequest = { showSavedPicker = false },
            title = { Text("选择已保存字幕") },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (savedProjects.isEmpty()) {
                        Text(
                            "还没有已保存的字幕项目。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    savedProjects.forEach { project ->
                        TextButton(
                            onClick = {
                                cues = project.cues
                                subtitleName = project.name
                                showSavedPicker = false
                                scope.launch {
                                    snackbar.showSnackbar(
                                        "已套用「" + project.name + "」的 " +
                                            project.cues.size + " 条字幕",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                project.name + " · " + project.cues.size + " 条",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSavedPicker = false }) { Text("关闭") }
            },
        )
    }

    if (showBookmarks) {
        AlertDialog(
            onDismissRequest = { showBookmarks = false },
            title = { Text("书签") },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Button(
                        onClick = {
                            bookmarkStore.add(currentUri.toString(), positionMs)
                            bookmarks = bookmarkStore.list(currentUri.toString())
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("在当前位置添加书签") }
                    if (bookmarks.isEmpty()) {
                        Text(
                            "还没有书签。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        bookmarks.forEach { bookmark ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        exoPlayer.seekTo(bookmark.positionMs)
                                        positionMs = bookmark.positionMs
                                        showBookmarks = false
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    formatPlayerTime(bookmark.positionMs),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        bookmarkStore.remove(
                                            currentUri.toString(),
                                            bookmark.positionMs,
                                        )
                                        bookmarks = bookmarkStore.list(currentUri.toString())
                                    },
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "删除书签")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarks = false }) { Text("关闭") }
            },
        )
    }

    if (showStats) {
        val videoGroup = exoPlayer.currentTracks.groups
            .firstOrNull { it.type == C.TRACK_TYPE_VIDEO }
        val videoFormat = if (videoGroup != null && videoGroup.length > 0) {
            videoGroup.getTrackFormat(0)
        } else {
            null
        }
        AlertDialog(
            onDismissRequest = { showStats = false },
            title = { Text("播放统计") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "分辨率：" + (videoFormat?.width?.takeIf { it > 0 }?.let { w ->
                            w.toString() + "×" + (videoFormat.height ?: 0)
                        } ?: "未知"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "编码：" + (videoFormat?.sampleMimeType ?: "未知"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "帧率：" + (videoFormat?.frameRate?.takeIf { it > 0 }?.let {
                            String.format(java.util.Locale.US, "%.2f fps", it)
                        } ?: "未知"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "码率：" + (videoFormat?.bitrate?.takeIf { it > 0 }?.let {
                            (it / 1000).toString() + " kbps"
                        } ?: "未知"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "分辨率（解码）：" + exoPlayer.videoSize.let {
                            if (it.width > 0) it.width.toString() + "×" + it.height else "等待首帧"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "缓冲：" + exoPlayer.bufferedPercentage + "% · 位置 " +
                            formatPlayerTime(positionMs) + " / " + formatPlayerTime(durationMs),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "解码器：" + (decoderName ?: "等待首帧"),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "丢帧：" + droppedFrames + " 帧",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "解码方式：" + if (forceSoftware) "强制软解" else "自动（硬件优先）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            forceSoftware = !forceSoftware
                            decoderSettings.forceSoftware = forceSoftware
                            showStats = false
                            // Renderers are built once per playback service, so the
                            // service has to restart before the new selector applies.
                            runCatching {
                                exoPlayer.stop()
                                context.stopService(
                                    android.content.Intent(
                                        context,
                                        com.subflow.app.service.PlaybackService::class.java,
                                    ),
                                )
                            }
                            scope.launch {
                                snackbar.showSnackbar("已切换解码方式，重新打开视频后生效")
                            }
                        },
                    )
                    Text(
                        "切换会重启播放服务，重新打开视频后生效；软解兼容性更好、更费电。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showStats = false }) { Text("关闭") }
            },
        )
    }

    if (zoomMode) {
        Dialog(
            // Only the 完成 button closes this layer; the tap that opened it
            // must not be treated as an outside dismissal.
            onDismissRequest = { },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                dialogWindow?.let { window ->
                    window.setDimAmount(0f)
                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                }
                onDispose { }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.001f))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            videoScale = (videoScale * zoom).coerceIn(1f, 3f)
                            videoOffsetX = (videoOffsetX + pan.x).coerceIn(
                                -screenWidthPx,
                                screenWidthPx,
                            )
                            videoOffsetY = (videoOffsetY + pan.y).coerceIn(
                                -screenHeightPx,
                                screenHeightPx,
                            )
                        }
                    },
            ) {
                Text(
                    "双指缩放 · 拖动画面",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 24.dp)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            videoScale = 1f
                            videoOffsetX = 0f
                            videoOffsetY = 0f
                        },
                    ) { Text("还原") }
                    Button(onClick = { zoomMode = false }) { Text("完成") }
                }
            }
        }
    }

    if (showSeekDialog) {
        AlertDialog(
            onDismissRequest = { showSeekDialog = false },
            title = { Text("精确跳转") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        formatPlayerTime(positionMs) + " / " + formatPlayerTime(durationMs),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { seekBy(-5_000) }) { Text("-5 秒") }
                        OutlinedButton(onClick = { seekBy(-1_000) }) { Text("-1 秒") }
                        OutlinedButton(onClick = { seekBy(1_000) }) { Text("+1 秒") }
                        OutlinedButton(onClick = { seekBy(5_000) }) { Text("+5 秒") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { seekBy(-40) }) { Text("上一帧") }
                        OutlinedButton(onClick = { seekBy(40) }) { Text("下一帧") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { abStart = positionMs }) { Text("设为 A") }
                        OutlinedButton(onClick = { abEnd = positionMs }) { Text("设为 B") }
                        OutlinedButton(
                            onClick = {
                                abStart = -1L
                                abEnd = -1L
                            },
                        ) { Text("清除 A-B") }
                    }
                    Text(
                        if (abStart >= 0 && abEnd > abStart) {
                            "A-B 循环：" + formatPlayerTime(abStart) + " → " + formatPlayerTime(abEnd)
                        } else {
                            "A-B 循环：未设置"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSeekDialog = false }) { Text("关闭") }
            },
        )
    }

    if (showSleepPicker) {
        SleepTimerDialog(
            initialMinutes = sleepMinutes,
            onDismiss = { showSleepPicker = false },
            onConfirm = { minutes ->
                applySleepTimer(minutes)
                showSleepPicker = false
            },
        )
    }

    if (showExportMode) {
        AlertDialog(
            onDismissRequest = { showExportMode = false },
            title = { Text("导出 SRT") },
            text = {
                Column {
                    Text("选择导出内容（当前 " + cues.size + " 条）")
                    SubtitleDisplayMode.entries.forEach { mode ->
                        TextButton(
                            onClick = {
                                exportMode = mode
                                showExportMode = false
                                exportLauncher.launch(SrtWriter.suggestedName(currentName, mode))
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                when (mode) {
                                    SubtitleDisplayMode.SOURCE -> "仅原文"
                                    SubtitleDisplayMode.TRANSLATION -> "仅译文"
                                    SubtitleDisplayMode.BILINGUAL -> "双语（原文 + 译文）"
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportMode = false }) { Text("取消") }
            },
        )
    }

    if (showTranslate) {
        TranslateDialog(
            cues = cues,
            onDismiss = { showTranslate = false },
            onTranslated = { translated ->
                cues = translated
                editBase = translated
                SubtitleEditStore.clear(currentUri.toString())
                style = style.copy(displayMode = SubtitleDisplayMode.TRANSLATION)
                showTranslate = false
                scope.launch { snackbar.showSnackbar("翻译完成，已保留原时间轴") }
            },
        )
    }
}
@Composable
private fun SleepTimerDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val initial = if (initialMinutes > 0) initialMinutes else 30
    var hours by remember { mutableIntStateOf((initial / 60).coerceIn(0, 12)) }
    var minutes by remember { mutableIntStateOf(initial % 60) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("定时关闭") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumberWheel(
                        value = hours,
                        range = 0..12,
                        onChange = { hours = it },
                    )
                    Text("小时", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(12.dp))
                    NumberWheel(
                        value = minutes,
                        range = 0..59,
                        onChange = { minutes = it },
                    )
                    Text("分钟", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(hours * 60 + minutes) }) { Text("开始") }
        },
        dismissButton = {
            if (initialMinutes > 0) {
                TextButton(onClick = { onConfirm(0) }) { Text("关闭定时") }
            } else {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
private fun NumberWheel(
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
) {
    AndroidView(
        factory = { ctx ->
            NumberPicker(ctx).apply {
                minValue = range.first
                maxValue = range.last
                wrapSelectorWheel = true
                setFormatter { String.format(Locale.US, "%02d", it) }
                this.value = value
                setOnValueChangedListener { _, _, newValue -> onChange(newValue) }
                if (Build.VERSION.SDK_INT >= 29) {
                    setTextColor(android.graphics.Color.WHITE)
                }
            }
        },
        update = { picker ->
            if (picker.value != value) picker.value = value
        },
        modifier = Modifier.width(84.dp).height(168.dp),
    )
}

/** SF-B41: save the current video frame to Pictures/SubFlow. */
private fun saveScreenshotToGallery(
    context: Context,
    source: Bitmap,
    mirrored: Boolean,
): Boolean = runCatching {
    val bitmap = if (mirrored) {
        val matrix = Matrix().apply { setScale(-1f, 1f) }
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    } else {
        source
    }
    val name = "SubFlow_" +
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"

    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SubFlow")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        resolver.openOutputStream(uri)?.use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        } ?: return false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } else {
        // API 26-28: app-specific Pictures folder; no gallery write permission.
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            "SubFlow",
        ).apply { mkdirs() }
        val file = File(dir, name)
        FileOutputStream(file).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
    }
    if (bitmap !== source) bitmap.recycle()
    true
}.getOrDefault(false)

@Composable
private fun QueueBody(
    queue: List<LocalMedia>,
    queueIndex: Int,
    isFavorite: Boolean,
    repeatMode: Int,
    shuffleEnabled: Boolean,
    onPlayIndex: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onMode: (Int) -> Unit,
    onAddToPlaylist: () -> Unit,
    compact: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 14.dp else 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SectionLabel("播放模式", first = true)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = repeatMode == Player.REPEAT_MODE_OFF && !shuffleEnabled,
                onClick = { onMode(0) },
                label = { Text("顺序") },
            )
            FilterChip(
                selected = shuffleEnabled,
                onClick = { onMode(1) },
                label = { Text("随机") },
            )
            FilterChip(
                selected = repeatMode == Player.REPEAT_MODE_ONE && !shuffleEnabled,
                onClick = { onMode(2) },
                label = { Text("单曲循环") },
            )
        }

        SectionLabel("操作")
        ToggleRow("收藏本视频", isFavorite, { onToggleFavorite() })
        SettingRow("加入播放列表", onClick = onAddToPlaylist)

        SectionLabel("同目录队列")
        Text(
            if (queue.isEmpty()) "同目录没有其他视频" else "第 " +
                (queueIndex + 1).coerceAtLeast(1) + "/" + queue.size,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (queue.isEmpty()) {
            Text(
                "当前文件不在媒体库目录里，所以没有自动队列。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            queue.forEachIndexed { index, item ->
                val selected = index == queueIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            RoundedCornerShape(10.dp),
                        )
                        .clickable { onPlayIndex(index) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.name.ifBlank { "视频" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (selected) "正在播放" else "第 " + (index + 1) + " 个",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerQueueSheet(
    queue: List<LocalMedia>,
    queueIndex: Int,
    isFavorite: Boolean,
    repeatMode: Int,
    shuffleEnabled: Boolean,
    onPlayIndex: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMode: (Int) -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrimColor = Color.Transparent,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
    ) {
        Column(Modifier.padding(top = 16.dp)) {
            Text(
                "播放队列",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(6.dp))
            QueueBody(
                queue, queueIndex, isFavorite, repeatMode, shuffleEnabled,
                onPlayIndex, onToggleFavorite, onMode, onAddToPlaylist,
                compact = false,
            )
        }
    }
}

@Composable
private fun PlayerQueuePanel(
    queue: List<LocalMedia>,
    queueIndex: Int,
    isFavorite: Boolean,
    repeatMode: Int,
    shuffleEnabled: Boolean,
    onPlayIndex: (Int) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMode: (Int) -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { window ->
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
            onDispose { }
        }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().clickable { onDismiss() })
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(tween(240), initialOffsetY = { it }) + fadeIn(tween(160)),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.5f),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                    tonalElevation = 2.dp,
                ) {
                    Column(Modifier.padding(top = 18.dp)) {
                        Text(
                            "播放队列",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        QueueBody(
                            queue, queueIndex, isFavorite, repeatMode, shuffleEnabled,
                            onPlayIndex, onToggleFavorite, onMode, onAddToPlaylist,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}

/** PlayerView nests the surface inside AspectRatioFrameLayout, so walk down. */
private fun findTextureView(view: android.view.View?): android.view.TextureView? {
    if (view is android.view.TextureView) return view
    if (view is android.view.ViewGroup) {
        for (index in 0 until view.childCount) {
            findTextureView(view.getChildAt(index))?.let { return it }
        }
    }
    return null
}

private fun trackLabel(format: Format, fallback: String): String {
    format.label?.takeIf { it.isNotBlank() }?.let { return it }
    val language = format.language?.lowercase()?.substringBefore('-')
    return when (language) {
        "zh", "chi", "zho", "cmn" -> "中文"
        "ja", "jpn" -> "日语"
        "en", "eng" -> "英语"
        "ko", "kor" -> "韩语"
        "yue" -> "粤语"
        null, "", "und" -> fallback
        else -> language
    }
}

/** Embedded audio/text track choices shown as cycling rows in the more panel. */
private data class TrackUi(
    val audioLabels: List<String>,
    val audioSelection: Int,
    val onCycleAudio: () -> Unit,
    val textLabels: List<String>,
    val textSelection: Int,
    val onCycleText: () -> Unit,
    val onScreenshot: () -> Unit,
    val canScreenshot: Boolean,
    val sleepMinutes: Int,
    val onSleepTimer: () -> Unit,
    val endAction: Int,
    val onCycleEndAction: () -> Unit,
    val onSeek: () -> Unit,
    val directionLocked: Boolean,
    val onDirectionLock: (Boolean) -> Unit,
    val bookmarkCount: Int,
    val onBookmarks: () -> Unit,
    val immersive: Boolean,
    val onImmersiveChange: (Boolean) -> Unit,
    val onShare: () -> Unit,
    val onPickSaved: () -> Unit,
)

/** One playlist entry with a title so the notification / lock screen can show it. */
private fun playbackMediaItem(uri: Uri, title: String): MediaItem =
    MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri.toString())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist("SubFlow")
                .build(),
        )
        .build()

private fun formatPlayerTime(ms: Long): String {
    val safe = (ms / 1000).coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return minutes.toString() + ":" + seconds.toString().padStart(2, '0')
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MoreBody(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    tracks: TrackUi,
    videoDelayMs: Int,
    onVideoDelayChange: (Int) -> Unit,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit,
    mirrored: Boolean,
    onMirroredChange: (Boolean) -> Unit,
    videoScale: Float,
    onAdjustVideo: () -> Unit,
    onCycleScale: () -> Unit,
    videoRatio: Float?,
    onCycleVideoRatio: () -> Unit,
    onPrevCue: () -> Unit,
    onNextCue: () -> Unit,
    onStats: () -> Unit,
    pipRatioIndex: Int,
    onPipRatioChange: (Int) -> Unit,
    hasSubtitles: Boolean,
    onOpenStyle: () -> Unit,
    onTranslate: () -> Unit,
    onExport: () -> Unit,
    backgroundPlayback: Boolean,
    onBackgroundChange: (Boolean) -> Unit,
    compact: Boolean,
) {
    val speedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    val nextSpeed = speedOptions[(speedOptions.indexOf(speed).coerceAtLeast(0) + 1) % speedOptions.size]
    val pipLabels = listOf("16:9", "4:3", "1:1")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) SubFlowSpacing.withinGroup else SubFlowSpacing.cardPadding)
            .padding(bottom = SubFlowSpacing.betweenGroups),
        verticalArrangement = Arrangement.spacedBy(SubFlowSpacing.betweenGroups),
    ) {
        MoreSection("画面") {
            FlowRow(
                modifier = Modifier.padding(horizontal = SubFlowSpacing.cardPadding).padding(top = SubFlowSpacing.withinGroup),
                horizontalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
            ) {
                ResizeChip(
                    selected = resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    onClick = { onResizeModeChange(AspectRatioFrameLayout.RESIZE_MODE_FIT) },
                    label = "适应",
                )
                ResizeChip(
                    selected = resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                    onClick = { onResizeModeChange(AspectRatioFrameLayout.RESIZE_MODE_ZOOM) },
                    label = "裁剪",
                )
            }
            MoreToggleRow("镜像", mirrored, onMirroredChange)
            MoreSettingRow(
                title = "画面缩放",
                value = (videoScale * 100).toInt().toString() + "%",
                onClick = onCycleScale,
            )
            MoreSettingRow("双指调整画面", onClick = onAdjustVideo)
            MoreSettingRow(
                title = "画面比例",
                value = when (videoRatio) {
                    16f / 9f -> "16:9"
                    4f / 3f -> "4:3"
                    else -> "原始"
                },
                onClick = onCycleVideoRatio,
            )
            MoreSettingRow(
                title = "小窗比例",
                value = pipLabels[pipRatioIndex.coerceIn(0, pipLabels.lastIndex)],
                onClick = { onPipRatioChange((pipRatioIndex + 1) % pipLabels.size) },
            )
        }
        MoreSection("播放") {
            MoreSettingRow(title = "精确跳转", onClick = tracks.onSeek)
            MoreSettingRow(title = "播放统计", onClick = onStats)
            MoreSettingRow(
                title = "书签",
                value = tracks.bookmarkCount.toString() + " 个",
                onClick = tracks.onBookmarks,
            )
            MoreSettingRow(
                title = "播放速度",
                value = String.format(java.util.Locale.US, "%.2f", speed)
                    .trimEnd('0').trimEnd('.') + "×",
                onClick = { onSpeedChange(nextSpeed) },
            )
            if (tracks.audioLabels.size > 1) {
                MoreSettingRow(
                    title = "音轨",
                    value = tracks.audioLabels.getOrElse(tracks.audioSelection) { "音轨" },
                    onClick = tracks.onCycleAudio,
                )
            }
            if (tracks.textLabels.isNotEmpty()) {
                MoreSettingRow(
                    title = "内嵌字幕",
                    value = if (tracks.textSelection <= 0) {
                        "关"
                    } else {
                        tracks.textLabels.getOrElse(tracks.textSelection - 1) { "字幕" }
                    },
                    onClick = tracks.onCycleText,
                )
            }
            if (tracks.canScreenshot) {
                MoreSettingRow(title = "截图当前画面", onClick = tracks.onScreenshot)
            }
            MoreSettingRow(
                title = "定时关闭",
                value = if (tracks.sleepMinutes <= 0) "关闭" else tracks.sleepMinutes.toString() + " 分钟",
                onClick = tracks.onSleepTimer,
            )
            MoreSettingRow(
                title = "播放结束",
                value = when (tracks.endAction) {
                    1 -> "下一集"
                    2 -> "单集循环"
                    else -> "暂停"
                },
                onClick = tracks.onCycleEndAction,
            )
            MoreToggleRow("锁定方向", tracks.directionLocked, tracks.onDirectionLock)
            MoreToggleRow("沉浸式全屏", tracks.immersive, tracks.onImmersiveChange)
            MoreToggleRow("后台播放", backgroundPlayback, onBackgroundChange)
        }
        MoreSection("字幕") {
            MoreSettingRow("字幕提前 0.1 秒", onClick = { onVideoDelayChange(videoDelayMs - 100) })
            MoreSettingRow("字幕延后 0.1 秒", onClick = { onVideoDelayChange(videoDelayMs + 100) })
            MoreSettingRow(
                title = "本视频字幕延迟",
                value = String.format(java.util.Locale.US, "%+.1f s", videoDelayMs / 1000f),
                onClick = { onVideoDelayChange(0) },
            )
            MoreSettingRow("上一条字幕", enabled = hasSubtitles, onClick = onPrevCue)
            MoreSettingRow("下一条字幕", enabled = hasSubtitles, onClick = onNextCue)
            MoreSettingRow("分享字幕", enabled = hasSubtitles, onClick = tracks.onShare)
            MoreSettingRow("选择已保存字幕…", onClick = tracks.onPickSaved)
            MoreSettingRow("字幕样式与偏移", onClick = onOpenStyle)
            MoreSettingRow("翻译字幕", enabled = hasSubtitles, onClick = onTranslate)
            MoreSettingRow("导出 SRT", enabled = hasSubtitles, onClick = onExport)
        }
    }
}

@Composable
private fun MoreSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup)) {
        SectionHeading(title)
        SectionCard(
            modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
            contentPadding = 0.dp,
            content = content,
        )
    }
}

@Composable
private fun ResizeChip(selected: Boolean, onClick: () -> Unit, label: String) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        modifier = Modifier.heightIn(min = 48.dp),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected, borderColor = colors.onSurface.copy(alpha = 0.38f),
        ),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.onPrimaryContainer,
            selectedLeadingIconColor = colors.onPrimaryContainer,
        ),
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}

private fun Modifier.moreRow() = fillMaxWidth()
    .heightIn(min = 48.dp)
    .padding(horizontal = SubFlowSpacing.cardPadding, vertical = SubFlowSpacing.withinGroup)

@Composable
private fun MoreSettingRow(
    title: String,
    value: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).moreRow(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
    ) {
        Text(
            title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f),
        )
        if (value != null) {
            Text(
                value, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
        }
        Text("›", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun MoreToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange).moreRow(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            ),
        )
    }
}

@Composable
private fun SectionLabel(text: String, first: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = if (first) 2.dp else 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingRow(
    title: String,
    value: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.65f else 0.3f),
                RoundedCornerShape(10.dp),
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerMoreSheet(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    tracks: TrackUi,
    videoDelayMs: Int,
    onVideoDelayChange: (Int) -> Unit,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit,
    mirrored: Boolean,
    onMirroredChange: (Boolean) -> Unit,
    videoScale: Float,
    onAdjustVideo: () -> Unit,
    onCycleScale: () -> Unit,
    videoRatio: Float?,
    onCycleVideoRatio: () -> Unit,
    onPrevCue: () -> Unit,
    onNextCue: () -> Unit,
    onStats: () -> Unit,
    pipRatioIndex: Int,
    onPipRatioChange: (Int) -> Unit,
    hasSubtitles: Boolean,
    onOpenStyle: () -> Unit,
    onTranslate: () -> Unit,
    onExport: () -> Unit,
    backgroundPlayback: Boolean,
    onBackgroundChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)),
    ) {
        MoreBody(
            speed, onSpeedChange, tracks, videoDelayMs, onVideoDelayChange,
            resizeMode, onResizeModeChange, mirrored, onMirroredChange,
            videoScale, onAdjustVideo, onCycleScale, videoRatio, onCycleVideoRatio,
            onPrevCue, onNextCue, onStats,
            pipRatioIndex, onPipRatioChange, hasSubtitles,
            onOpenStyle, onTranslate, onExport,
            backgroundPlayback, onBackgroundChange,
            compact = false,
        )
    }
}

/** Landscape: opaque panel rising from the bottom right. */
@Composable
private fun PlayerMorePanel(
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    tracks: TrackUi,
    videoDelayMs: Int,
    onVideoDelayChange: (Int) -> Unit,
    resizeMode: Int,
    onResizeModeChange: (Int) -> Unit,
    mirrored: Boolean,
    onMirroredChange: (Boolean) -> Unit,
    videoScale: Float,
    onAdjustVideo: () -> Unit,
    onCycleScale: () -> Unit,
    videoRatio: Float?,
    onCycleVideoRatio: () -> Unit,
    onPrevCue: () -> Unit,
    onNextCue: () -> Unit,
    onStats: () -> Unit,
    pipRatioIndex: Int,
    onPipRatioChange: (Int) -> Unit,
    hasSubtitles: Boolean,
    onOpenStyle: () -> Unit,
    onTranslate: () -> Unit,
    onExport: () -> Unit,
    backgroundPlayback: Boolean,
    onBackgroundChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Kill the Dialog's own dim + system insets: the panel must touch the
        // screen edges and the video must not get a black fog.
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { window ->
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
            onDispose { }
        }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        Box(Modifier.fillMaxSize()) {
            // Transparent click-catcher: no scrim over the video.
            Box(Modifier.fillMaxSize().clickable { onDismiss() })
            AnimatedVisibility(
                visible = shown,
                // Right half, but the panel itself rises from the bottom edge.
                enter = slideInVertically(
                    animationSpec = tween(240),
                    initialOffsetY = { it },
                ) + fadeIn(tween(160)),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.5f),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                    tonalElevation = 2.dp,
                ) {
                    Column(Modifier.padding(top = 18.dp)) {
                        Text(
                            "更多",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        MoreBody(
                            speed, onSpeedChange, tracks, videoDelayMs, onVideoDelayChange,
                            resizeMode, onResizeModeChange, mirrored, onMirroredChange,
                            videoScale, onAdjustVideo, onCycleScale, videoRatio, onCycleVideoRatio,
                            onPrevCue, onNextCue, onStats,
                            pipRatioIndex, onPipRatioChange, hasSubtitles,
                            onOpenStyle, onTranslate, onExport,
                            backgroundPlayback, onBackgroundChange,
                            compact = true,
                        )
                    }
                }
            }
        }
    }
}
