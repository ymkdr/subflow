package com.subflow.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.subflow.app.data.LoadedSubtitle
import com.subflow.app.data.PlayerPreferences
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitleEditStore
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.SubtitleParser
import com.subflow.app.data.SubtitlePosition
import com.subflow.app.data.SrtWriter
import com.subflow.app.data.SubtitleRepository
import com.subflow.app.data.SubtitleStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    videoUri: Uri,
    videoName: String,
    initialCues: List<SubtitleCue> = emptyList(),
    initialSubtitleName: String = "",
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val preferences = remember { PlayerPreferences(context) }
    var style by remember { mutableStateOf(preferences.load()) }
    // Keyed by the video: without the key a second video kept the previous
    // subtitles because Compose reused the remembered state.
    val savedProject = remember(videoUri) {
        SubtitleProjectStore.load(context, videoUri.toString())
    }
    var editBase by remember(videoUri) { mutableStateOf(initialCues) }
    var cues by remember(videoUri) {
        mutableStateOf(
            SubtitleEditStore.editedFor(videoUri.toString(), initialCues)
                ?: initialCues.ifEmpty { savedProject?.cues.orEmpty() },
        )
    }
    var subtitleName by remember(videoUri) {
        mutableStateOf(initialSubtitleName.ifBlank { savedProject?.name.orEmpty() })
    }
    // Also persists automatic generation and every edit; small JSON, no DB.
    LaunchedEffect(videoUri, cues) {
        if (cues.isNotEmpty()) {
            SubtitleProjectStore.save(context, videoUri.toString(), videoName, cues)
        }
    }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionAt by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var showTranslate by remember { mutableStateOf(false) }
    var exportMode by remember { mutableStateOf(style.displayMode) }
    var showExportMode by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    val renderersFactory = remember(context) {
        // Some devices expose a broken hardware decoder first; fall back to
        // another codec instead of failing the whole playback.
        DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    }

    val exoPlayer = remember(videoUri, renderersFactory) {
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
            playWhenReady = true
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
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            isPlaying = exoPlayer.isPlaying
            delay(80)
        }
    }

    LaunchedEffect(style) {
        preferences.save(style)
    }

    LaunchedEffect(controlsVisible, isPlaying, interactionAt) {
        if (!controlsVisible || !isPlaying) return@LaunchedEffect
        delay(3_500)
        controlsVisible = false
    }

    BackHandler {
        exoPlayer.pause()
        onBack()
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
                        SubtitleEditStore.clear(videoUri.toString())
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

    val lookupPosition = positionMs + style.offsetMs
    val currentCue = remember(cues, lookupPosition) {
        SubtitleParser.findCue(cues, lookupPosition)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = { it.player = exoPlayer },
            modifier = Modifier.fillMaxSize(),
        )

        SubtitleOverlay(
            cue = currentCue,
            style = style,
            modifier = Modifier
                .align(
                    if (style.position == SubtitlePosition.TOP) Alignment.TopCenter else Alignment.BottomCenter,
                )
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

        if (cues.isEmpty()) {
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures {
                        controlsVisible = !controlsVisible
                        if (controlsVisible) interactionAt++
                    }
                },
        )

        if (controlsVisible) {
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
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = videoName,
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
            IconButton(onClick = {
                if (cues.isEmpty()) {
                    scope.launch { snackbar.showSnackbar("请先导入 SRT 字幕") }
                } else {
                    showTranslate = true
                }
            }) {
                Icon(Icons.Filled.Translate, contentDescription = "翻译字幕", tint = Color.White)
            }
            IconButton(onClick = {
                if (cues.isEmpty()) {
                    scope.launch { snackbar.showSnackbar("没有可导出的字幕") }
                } else {
                    showExportMode = true
                }
            }) {
                Icon(Icons.Filled.SaveAlt, contentDescription = "导出 SRT", tint = Color.White)
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(Icons.Filled.Settings, contentDescription = "字幕设置", tint = Color.White)
            }
        }
        }

        if (durationMs > 0L) {
            if (controlsVisible) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                            ),
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 10.dp),
                ) {
                    val shown = (seekPreview ?: positionMs).coerceIn(0L, durationMs)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatPlayerTime(shown), color = Color(0xFFD7DCE6), style = MaterialTheme.typography.labelSmall)
                        Text(formatPlayerTime(durationMs), color = Color(0xFFD7DCE6), style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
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

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 140.dp),
        )
    }

    if (showSettings) {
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

    if (showEditor) {
        SubtitleEditorSheet(
            cues = cues,
            positionMs = positionMs,
            initialMode = style.displayMode,
            onCuesChange = { edited ->
                cues = edited
                SubtitleEditStore.save(videoUri.toString(), editBase, edited)
            },
            onDismiss = { showEditor = false },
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
                                exportLauncher.launch(SrtWriter.suggestedName(videoName, mode))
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
                SubtitleEditStore.clear(videoUri.toString())
                style = style.copy(displayMode = SubtitleDisplayMode.TRANSLATION)
                showTranslate = false
                scope.launch { snackbar.showSnackbar("翻译完成，已保留原时间轴") }
            },
        )
    }
}
private fun formatPlayerTime(ms: Long): String {
    val safe = (ms / 1000).coerceAtLeast(0)
    val minutes = safe / 60
    val seconds = safe % 60
    return minutes.toString() + ":" + seconds.toString().padStart(2, '0')
}
