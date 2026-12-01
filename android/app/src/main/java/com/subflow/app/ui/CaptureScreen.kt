package com.subflow.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.subflow.app.data.CaptureHub
import com.subflow.app.data.CaptureStatus
import com.subflow.app.data.LiveCaptionHub
import com.subflow.app.data.LiveModelSelection
import com.subflow.app.data.ModelDownloader
import com.subflow.app.data.ModelManager
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.AsrLanguage
import com.subflow.app.service.OverlaySubtitleService
import com.subflow.app.service.SystemAudioService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * SF-401 setup/recording screen for system-audio capture.
 *
 * The screen only asks for consent and starts the foreground service; the
 * recording itself keeps running when the user leaves for another app.
 */
@Composable
fun CaptureScreen(
    onBack: () -> Unit,
    onStopRequested: () -> Unit,
) {
    val context = LocalContext.current
    val projectionManager = remember { context.getSystemService(MediaProjectionManager::class.java) }
    var status by remember { mutableStateOf<CaptureStatus>(CaptureHub.status.value) }
    var message by remember { mutableStateOf<String?>(null) }
    val recognition = remember { RecognitionSettings(context) }
    var language by remember { mutableStateOf(recognition.language) }
    val scope = rememberCoroutineScope()
    val liveSpec = remember(language) { LiveModelSelection.specFor(language) }
    var streamingInstalled by remember(language) {
        mutableStateOf(liveSpec != null && ModelManager.isInstalled(context, liveSpec))
    }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var liveOverlay by remember { mutableStateOf(false) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val live by LiveCaptionHub.state.collectAsState()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    LaunchedEffect(Unit) {
        CaptureHub.status.collect { status = it }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentSpec = LiveModelSelection.specFor(RecognitionSettings(context).language)
                streamingInstalled =
                    currentSpec != null && ModelManager.isInstalled(context, currentSpec)
                overlayGranted = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun downloadStreamingModel() {
        val spec = liveSpec ?: return
        if (downloading) return
        downloading = true
        downloadProgress = 0f
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ModelDownloader.install(context, spec) { progress ->
                        mainHandler.post { downloadProgress = progress }
                    }
                }
            }
            downloading = false
            streamingInstalled = ModelManager.isInstalled(context, spec)
            result.onSuccess { message = "实时字幕模型已安装" }
                .onFailure { message = it.message ?: "下载失败，请检查网络" }
        }
    }

    val consent = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            runCatching { SystemAudioService.start(context, result.resultCode, data) }
                .onFailure { message = it.message ?: "无法启动录制" }
            if (liveOverlay && overlayGranted && streamingInstalled && liveSpec != null) {
                runCatching { OverlaySubtitleService.startLive(context) }
                    .onFailure { message = "实时字幕启动失败：" + (it.message ?: "未知错误") }
            }
            message = "开始录制：切到视频 App 播放，停止后会自动生成字幕。"
        } else {
            message = "没有授权，无法采集系统声音。"
        }
    }
    val audioPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            runCatching { consent.launch(projectionManager.createScreenCaptureIntent()) }
                .onFailure { message = "这台设备无法弹出录屏授权页。" }
        } else {
            message = "需要「录音」权限才能采集系统声音。"
        }
    }

    fun begin() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        runCatching { consent.launch(projectionManager.createScreenCaptureIntent()) }
            .onFailure { message = "这台设备无法弹出录屏授权页。" }
    }

    // Recording keeps running in the foreground service when the user leaves;
    // it can be stopped from the notification or by coming back here.
    BackHandler { onBack() }

    val recording = status as? CaptureStatus.Recording

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF111827), Color(0xFF0E0E10))),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = Color.White,
                )
            }
            Text(
                "录制系统声音",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
        }

        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(
                "把其他 App 正在播放的声音录下来，停止后按音频生成字幕。不保存画面。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFBFC4CF),
            )
            Spacer(Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17181C)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = Color(0xFF8AB4FF))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                recording != null -> "正在录制 " + formatCaptureTime(recording.elapsedMs)
                                status is CaptureStatus.Finishing -> "正在收尾…"
                                status is CaptureStatus.Failed -> "录制失败"
                                else -> "未在录制"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                    }
                    if (recording != null) {
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(Color(0xFF25272E), RoundedCornerShape(3.dp)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((recording.level * 8f).coerceIn(0.01f, 1f))
                                    .height(6.dp)
                                    .background(Color(0xFF7BD88F), RoundedCornerShape(3.dp)),
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (recording.level < 0.002f) {
                                "几乎没有声音：确认视频在播放，或这个 App 禁止被采集（DRM / 版权）。"
                            } else {
                                "有声音输入。停止后会自动识别并翻译。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (recording.level < 0.002f) Color(0xFFFFB4AB) else Color(0xFF9AA1AE),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("识别语言", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                "录屏只按这里选的语言识别：中文视频请选「中文」或「自动」，选「日语」会把中文硬解成日文假名。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AsrLanguage.AUTO to "自动",
                    AsrLanguage.ZH to "中文",
                    AsrLanguage.JA to "日语",
                    AsrLanguage.EN to "英语",
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = language == value,
                        onClick = {
                            language = value
                            recognition.language = value
                        },
                        label = { Text(label) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17181C)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "实时字幕（可选）",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            when {
                                liveSpec == null -> "不可用"
                                streamingInstalled -> "已安装"
                                else -> "未安装"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (streamingInstalled) Color(0xFF7BD88F) else Color(0xFFFFB4AB),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val liveSupported = liveSpec != null
                    if (streamingInstalled && liveSupported) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = liveOverlay,
                                onCheckedChange = { liveOverlay = it },
                                enabled = recording == null,
                            )
                            Text(
                                "同时悬浮显示实时字幕（盖在其他 App 上）",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD7DCE6),
                            )
                        }
                        if (!overlayGranted) {
                            Text(
                                "需要悬浮窗权限：到首页「悬浮字幕」页授权后再回来。",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFB4AB),
                            )
                        }
                    }
                    if (liveSpec == null) {
                        Text(
                            "实时字幕需要明确选择中文 / 日语 / 英语；「自动」模式不支持实时字幕。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9AA1AE),
                        )
                    } else if (!streamingInstalled) {
                        Text(
                            "实时字幕需要按需下载 " + liveSpec.sizeLabel +
                                " 的流式模型：不内置、不在安装时下载，只在你点下载时从国内镜像获取。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9AA1AE),
                        )
                        Spacer(Modifier.height(8.dp))
                        if (downloading) {
                            Text(
                                "下载中 " + (downloadProgress * 100).toInt() + "%",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8AB4FF),
                            )
                        } else {
                            OutlinedButton(
                                onClick = { downloadStreamingModel() },
                                shape = RoundedCornerShape(10.dp),
                            ) { Text("下载流式模型（" + liveSpec.sizeLabel + "）") }
                        }
                    } else if (recording != null) {
                        val finals = live.finals.takeLast(2)
                        if (finals.isEmpty() && live.partial.isBlank()) {
                            Text(
                                "等待说话…",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF9AA1AE),
                            )
                        } else {
                            finals.forEach { line ->
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            if (live.partial.isNotBlank()) {
                                Text(
                                    live.partial,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF9AA1AE),
                                )
                            }
                        }
                    } else {
                        Text(
                            "录制时会在这里实时显示识别到的句子；停止后照常生成完整字幕。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9AA1AE),
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            if (recording == null) {
                Button(
                    onClick = { begin() },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                    enabled = status !is CaptureStatus.Finishing,
                ) { Text("开始录制（需要录屏授权）") }
            } else {
                Button(
                    onClick = {
                        SystemAudioService.stop(context)
                        if (liveOverlay) OverlaySubtitleService.stop(context)
                        onStopRequested()
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("停止并生成字幕")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onBack() },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("继续录制（回首页）") }
            }

            val error = status as? CaptureStatus.Failed
            val text = message ?: error?.message
            if (text != null) {
                Spacer(Modifier.height(12.dp))
                Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFB4AB))
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "能录到：普通视频/音乐/浏览器播放的声音。录不到：Netflix 等 DRM 内容、通话、被 App 主动禁止采集的声音、静音状态。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "录制期间可以切到别的 App 或回桌面，只要那个 App 还在出声就会继续录；锁屏或国产 ROM 杀后台可能中断。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "录完再识别，时间轴从录制开始算；要盖在视频上看，用首页「悬浮字幕」选这个项目，再用「时间轴 ±」对齐。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun formatCaptureTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return (total / 60).toString() + ":" + (total % 60).toString().padStart(2, '0')
}