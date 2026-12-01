package com.subflow.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.subflow.app.data.OverlayConfig
import com.subflow.app.data.OverlayHub
import com.subflow.app.data.OverlayPreferences
import com.subflow.app.data.OverlayStatus
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.service.OverlaySubtitleService

/**
 * SF-403 setup screen: permission, which subtitle project to float, look and
 * placement. The actual window lives in OverlaySubtitleService so it keeps
 * working while the user is inside another app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlayScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = remember { OverlayPreferences(context) }
    var config by remember { mutableStateOf(preferences.load()) }
    var projects by remember { mutableStateOf(SubtitleProjectStore.list(context)) }
    var granted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var status by remember { mutableStateOf<OverlayStatus>(OverlayHub.status.value) }
    var message by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        projects = SubtitleProjectStore.list(context)
        granted = Settings.canDrawOverlays(context)
        // The overlay service persists drag positions; without this reload the
        // screen kept a stale copy and starting again snapped the subtitles
        // back to the old place.
        config = preferences.load()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        OverlayHub.status.collect { status = it }
    }

    fun update(transform: (OverlayConfig) -> OverlayConfig) {
        val next = transform(config).normalized()
        config = next
        preferences.save(next)
    }

    val overlayPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        granted = Settings.canDrawOverlays(context)
        if (!granted) message = "还没有获得权限，系统里叫「显示在其他应用上层」。"
    }
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            ("package:" + context.packageName).toUri(),
        )
        runCatching { overlayPermission.launch(intent) }.onFailure {
            message = "这台设备没有打开权限页，请到系统设置、应用、SubFlow 里找「显示在其他应用上层」。"
        }
    }

    fun startOverlay() {
        if (!granted) {
            requestOverlayPermission()
            return
        }
        if (config.projectUri.isBlank() || projects.none { it.uri == config.projectUri }) {
            message = "先选一个字幕项目；没有的话回首页生成一条。"
            return
        }
        // The store is authoritative: the service writes drag positions and
        // every control on this screen already writes through on change.
        val latest = preferences.load().normalized()
        config = latest
        preferences.save(latest)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        runCatching { OverlaySubtitleService.start(context) }
            .onFailure { message = it.message ?: "无法启动悬浮字幕" }
        message = "已开始计时：现在切到别的 App 播放视频，字幕会浮在它上面。"
    }

    val showing = status as? OverlayStatus.Showing

    /**
     * SF-404: while the overlay is running the service owns the offset (so the
     * change applies immediately and lands in the notification); otherwise this
     * screen writes it to SharedPreferences for the next start.
     */
    fun nudgeDelay(deltaMs: Long) {
        val next = (config.delayMs + deltaMs).coerceIn(-30_000L, 30_000L)
        config = config.copy(delayMs = next)
        if (showing != null) {
            OverlaySubtitleService.nudgeDelay(context, deltaMs)
        } else {
            preferences.save(config)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("悬浮字幕") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(20.dp),
        ) {
            Text(
                "看别的 App 里的视频时，把 SubFlow 的字幕浮在画面上。只显示已经生成好的字幕，不读取其他 App 的画面。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF17181C)),
                shape = RoundedCornerShape(14.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (granted) "权限已授予" else "需要「显示在其他应用上层」权限",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            if (granted) "已开启" else "未授权",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (granted) Color(0xFF7BD88F) else Color(0xFFFFB4AB),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "这是系统级悬浮窗权限，只用来画字幕；小窗播放（PiP）不需要它。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9AA1AE),
                    )
                    if (!granted) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { requestOverlayPermission() }) {
                            Text("去授权")
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("1 · 选择字幕项目", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Spacer(Modifier.height(8.dp))
            if (projects.isEmpty()) {
                Text(
                    "还没有已保存的字幕。回首页生成一条，或在播放器里导入 SRT 后再来。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9AA1AE),
                )
            } else {
                projects.take(6).forEach { project ->
                    ProjectRow(
                        project = project,
                        selected = project.uri == config.projectUri,
                        onClick = {
                            update {
                                it.copy(projectUri = project.uri, projectName = project.name)
                            }
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("2 · 显示内容", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleDisplayMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.displayMode == mode,
                        onClick = { update { it.copy(displayMode = mode) } },
                        label = {
                            Text(
                                when (mode) {
                                    SubtitleDisplayMode.SOURCE -> "原文"
                                    SubtitleDisplayMode.TRANSLATION -> "译文"
                                    SubtitleDisplayMode.BILINGUAL -> "双语"
                                },
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("3 · 字号与位置", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                "字号 " + config.fontSizeSp.toInt() + " sp · 启动后可以直接拖动字幕微调",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Slider(
                value = config.fontSizeSp,
                onValueChange = { update { current -> current.copy(fontSizeSp = it) } },
                valueRange = 14f..34f,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "上部" to 0.12f,
                    "中间" to 0.42f,
                    "下部" to 0.76f,
                ).forEach { (label, y) ->
                    FilterChip(
                        selected = config.yFraction == y,
                        onClick = { update { it.copy(yFraction = y) } },
                        label = { Text(label) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("4 · 字幕同步", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Spacer(Modifier.height(4.dp))
            Text(
                "对不上口型时手动微调：字幕偏早就点「字幕晚」，偏晚就点「字幕早」。通知栏里也能调。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = false,
                    onClick = { nudgeDelay(-500L) },
                    label = { Text("字幕晚 0.5s") },
                )
                FilterChip(
                    selected = false,
                    onClick = { nudgeDelay(500L) },
                    label = { Text("字幕早 0.5s") },
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = false,
                    onClick = { nudgeDelay(-100L) },
                    label = { Text("字幕晚 0.1s") },
                )
                FilterChip(
                    selected = false,
                    onClick = { nudgeDelay(100L) },
                    label = { Text("字幕早 0.1s") },
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "当前偏移：" + delayLabel(config.delayMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8AB4FF),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val current = config.delayMs
                    if (showing != null && current != 0L) {
                        OverlaySubtitleService.nudgeDelay(context, -current)
                    } else {
                        preferences.save(config.copy(delayMs = 0L))
                    }
                    config = config.copy(delayMs = 0L)
                }) { Text("归零") }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "时间轴（录屏生成的字幕对不上视频时用）：",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = { OverlaySubtitleService.seek(context, -60_000L) },
                    enabled = showing != null,
                ) { Text("−1 分") }
                TextButton(
                    onClick = { OverlaySubtitleService.seek(context, -10_000L) },
                    enabled = showing != null,
                ) { Text("−10 秒") }
                TextButton(
                    onClick = { OverlaySubtitleService.seek(context, 10_000L) },
                    enabled = showing != null,
                ) { Text("+10 秒") }
                TextButton(
                    onClick = { OverlaySubtitleService.seek(context, 60_000L) },
                    enabled = showing != null,
                ) { Text("+1 分") }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { startOverlay() },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Layers, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (showing == null) "开始悬浮显示" else "重新开始（从 0:00 计时）")
            }
            if (showing != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        OverlaySubtitleService.stop(context)
                        status = OverlayStatus.Idle
                    },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("停止悬浮字幕")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    overlayStatusLine(showing),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8AB4FF),
                )
            }

            val text = message
            if (text != null) {
                Spacer(Modifier.height(10.dp))
                Text(text, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8AB4FF))
            }

            Spacer(Modifier.height(20.dp))
            Text(
                "用法：点「开始」后立刻切到视频 App 并从片头播放，字幕按点击时刻从 0:00 计时。点字幕可暂停或继续，拖动字幕可挪位置；通知栏里也能暂停或关闭。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { requestOverlayPermission() }) {
                Text("打开系统权限页", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ProjectRow(
    project: SavedSubtitleProject,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .background(
                if (selected) Color(0xFF1F2A3D) else Color(0xFF17181C),
                RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                project.name.ifBlank { "视频" },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                (if (project.kind == SavedSubtitleProject.KIND_CAPTURE) "系统音频 · " else "") +
                    project.cues.size.toString() + " 条字幕",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9AA1AE),
            )
        }
        Text(
            if (selected) "已选择" else "选择",
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color(0xFF7BD88F) else Color(0xFF8AB4FF),
        )
    }
}

private fun delayLabel(delayMs: Long): String {
    if (delayMs == 0L) return "无偏移"
    val seconds = kotlin.math.abs(delayMs) / 1000.0
    val text = String.format(java.util.Locale.US, "%.1f s", seconds)
    return if (delayMs > 0) "字幕提前 " + text else "字幕延后 " + text
}

private fun overlayStatusLine(showing: OverlayStatus.Showing): String {
    val name = showing.projectName.ifBlank { "字幕" }
    val state = if (showing.paused) "已暂停" else "正在显示"
    return state + " · " + name
}