package com.subflow.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subflow.app.data.BundledModel
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStore
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.ModelDownloader
import com.subflow.app.data.ModelManager
import com.subflow.app.data.ModelSelection
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.VadMode
import com.subflow.app.service.GenerationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateScreen(
    videoUri: Uri,
    videoName: String,
    audioOnly: Boolean,
    onBack: () -> Unit,
    onReady: (List<SubtitleCue>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recognition = remember { RecognitionSettings(context) }
    val language = recognition.language
    val strongBackgroundAudio = recognition.vadMode == VadMode.STRONG_BGM
    val spec = ModelSelection.resolveFor(context, language)

    var modelMissing by remember { mutableStateOf(!ModelManager.isInstalled(context, spec)) }
    var installing by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val savedProject = remember(videoUri) {
        SubtitleProjectStore.load(context, videoUri.toString())?.takeIf { it.cues.isNotEmpty() }
    }
    var useSaved by remember(videoUri) { mutableStateOf(savedProject != null) }
    val status by GenerationHub.status.collectAsState()

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* denied still works, the notification is just hidden */ }

    // Offline build: install the bundled model before starting.
    LaunchedEffect(attempt) {
        if (useSaved) return@LaunchedEffect
        if (modelMissing && BundledModel.isAvailable(context, spec)) {
            installing = true
            runCatching {
                withContext(Dispatchers.IO) {
                    BundledModel.install(context, spec) { p -> downloadProgress = p }
                }
            }.onFailure { error = it.message }
            installing = false
            modelMissing = !ModelManager.isInstalled(context, spec)
        }
    }

    LaunchedEffect(attempt, modelMissing, useSaved) {
        if (useSaved) return@LaunchedEffect
        if (modelMissing) return@LaunchedEffect
        if (status is GenerationStatus.Running) return@LaunchedEffect
        // A finished result belongs to its own video. For a different video we
        // must start fresh; otherwise the old cues are shown immediately and
        // the new video is never recognized.
        val currentResult = status
        if (currentResult is GenerationStatus.Done &&
            currentResult.videoUri == videoUri.toString()
        ) {
            return@LaunchedEffect
        }
        error = null
        if (status !is GenerationStatus.Running) GenerationHub.reset()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching {
            GenerationService.start(context, videoUri, videoName, audioOnly)
        }.onFailure { throwable ->
            error = "无法启动后台任务：" + (throwable.message ?: "请回到应用前台重试")
        }
    }

    LaunchedEffect(status) {
        val current = status
        if (current is GenerationStatus.Done && current.videoUri == videoUri.toString()) {
            // Consume here too: otherwise the app-level resume logic reopens
            // the player every time the user goes back to the home screen.
            GenerationHub.resultConsumed = true
            onReady(current.cues)
        }
        if (current is GenerationStatus.Failed) {
            error = current.message
        }
    }

    val running = status is GenerationStatus.Running
    val stage = if (useSaved) {
        "已找到保存的字幕"
    } else when (val current = status) {
        is GenerationStatus.Running -> current.stage
        is GenerationStatus.Done -> "完成"
        is GenerationStatus.Failed -> "已中断"
        GenerationStatus.Idle -> "准备中…"
    }
    val progress = if (useSaved) 1f else when (val current = status) {
        is GenerationStatus.Running -> current.progress
        is GenerationStatus.Done -> 1f
        else -> 0f
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("生成中文字幕", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (running) GenerationService.cancel(context)
                        onBack()
                    }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(videoName, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            if (strongBackgroundAudio && !useSaved) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "强背景音模式：适合稀疏人声；密集播报可能漏句，字幕时间可能不准。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFB74D),
                )
            }
            if (useSaved && savedProject != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "这条视频已有保存的字幕（" + savedProject.cues.size + " 条），不需要重新识别。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onReady(savedProject.cues) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("直接打开") }
                TextButton(onClick = {
                    useSaved = false
                    attempt++
                }) { Text("重新生成") }
            }
            Spacer(Modifier.height(20.dp))
            Text(stage, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                (progress * 100).toInt().toString() + "%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (running) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "可以锁屏或切到别的应用，生成会在通知栏继续。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val resumable = remember(videoUri) {
                    GenerationStore.load(context, videoUri.toString(), language) != null
                }
                TextButton(onClick = {
                    GenerationService.cancel(context)
                }) {
                    Text("取消生成")
                }
                if (resumable) {
                    TextButton(onClick = {
                        GenerationService.cancel(context)
                        GenerationHub.reset()
                        scope.launch {
                            delay(500)
                            GenerationService.start(
                                context, videoUri, videoName, audioOnly, restart = true,
                            )
                        }
                    }) {
                        Text("放弃上次进度，重新开始")
                    }
                }
            }

            if (modelMissing) {
                Spacer(Modifier.height(20.dp))
                Text(
                    ModelManager.installationHint(context, spec),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF17181C), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                if (installing) {
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "安装中 " + (downloadProgress * 100).toInt() + "%",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Button(
                        onClick = {
                            installing = true
                            downloadProgress = 0f
                            error = null
                            scope.launch {
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        ModelDownloader.install(context, spec) { p ->
                                            downloadProgress = p
                                        }
                                    }
                                }.onSuccess {
                                    modelMissing = false
                                    attempt++
                                }.onFailure { throwable ->
                                    error = throwable.message ?: "模型下载失败"
                                }
                                installing = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("下载模型（" + spec.sizeLabel + "）")
                    }
                }
            }

            val message = error
            if (message != null) {
                Spacer(Modifier.height(24.dp))
                Text(
                    message,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF2A1B1B), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    color = Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth()) {
                    Text("重试")
                }
            }
        }
    }
}
