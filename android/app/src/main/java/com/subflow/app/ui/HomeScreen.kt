package com.subflow.app.ui

import com.subflow.app.ui.components.appCard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.library.LibraryVideo

/**
 * Home (batch 2 layout).
 *
 * One primary action (pick a file, generate subtitles), the alternatives as
 * text next to it, tools as a single compact row, and recent subtitles shown
 * as a horizontal strip instead of an endless vertical list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onPickVideo: () -> Unit,
    onGenerate: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenOverlay: () -> Unit = {},
    onCaptureAudio: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    language: AsrLanguage = AsrLanguage.AUTO,
    onLanguageChange: (AsrLanguage) -> Unit = {},
    strongBackgroundAudio: Boolean = false,
    onStrongBackgroundChange: (Boolean) -> Unit = {},
    generateTranslate: Boolean = true,
    onGenerateTranslateChange: (Boolean) -> Unit = {},
    translationSummary: String = "",
    pendingName: String? = null,
    pendingDone: Int = 0,
    onResumePending: () -> Unit = {},
    onDiscardPending: () -> Unit = {},
    runningStage: String? = null,
    runningProgress: Float = 0f,
    onOpenRunning: () -> Unit = {},
    onCancelRunning: () -> Unit = {},
    recentProjects: List<SavedSubtitleProject> = emptyList(),
    onOpenProject: (SavedSubtitleProject) -> Unit = {},
    continueWatching: List<LibraryVideo> = emptyList(),
    onOpenHistoryVideo: (LibraryVideo) -> Unit = {},
    scrollState: ScrollState,
) {
    var showOptions by remember { mutableStateOf(false) }
    var showMoreLanguages by remember { mutableStateOf(false) }
    val running = runningStage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "SubFlow",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "外文视频 · 中文字幕",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = "设置",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val onboardingContext = LocalContext.current

        // Update check: silent, best effort, and never for a version the user
        // already waved away.
        val updatePrefs = remember {
            onboardingContext.getSharedPreferences(
                "subflow_update",
                android.content.Context.MODE_PRIVATE,
            )
        }
        var update by remember { mutableStateOf<com.subflow.app.data.UpdateInfo?>(null) }
        LaunchedEffect(Unit) {
            val found = com.subflow.app.data.UpdateChecker.check(onboardingContext)
            val skipped = updatePrefs.getInt("skipped_version_code", 0)
            if (found != null && found.url.isNotBlank() && found.versionCode != skipped) {
                update = found
            }
        }
        fun dismissUpdate(info: com.subflow.app.data.UpdateInfo?) {
            info?.let {
                updatePrefs.edit().putInt("skipped_version_code", it.versionCode).apply()
            }
            update = null
        }
        val pendingUpdate = update
        if (pendingUpdate != null) {
            AlertDialog(
                onDismissRequest = { dismissUpdate(pendingUpdate) },
                title = { Text("有新版本 " + pendingUpdate.versionName) },
                text = {
                    Text(
                        pendingUpdate.notes.ifBlank { "建议更新到最新版本。" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            runCatching {
                                onboardingContext.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(pendingUpdate.url),
                                    ),
                                )
                            }
                            dismissUpdate(pendingUpdate)
                        },
                    ) { Text("去下载") }
                },
                dismissButton = {
                    TextButton(onClick = { dismissUpdate(pendingUpdate) }) {
                        Text("以后再说")
                    }
                },
            )
        }

        // First run: three sentences that explain the whole flow, then never again.
        val prefs = remember {
            onboardingContext.getSharedPreferences(
                "subflow_onboarding",
                android.content.Context.MODE_PRIVATE,
            )
        }
        var showOnboarding by remember {
            mutableStateOf(!prefs.getBoolean("seen", false))
        }
        if (showOnboarding) {
            Spacer(Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "三步就能出中文字幕",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "① 选视频 → ② 自动识别外语并翻译 → ③ 字幕自动保存，可编辑、导出、分享。\n" +
                            "翻译默认在本机完成；第一次用某种语言需要联网下载模型（设置 → 翻译）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            prefs.edit().putBoolean("seen", true).apply()
                            showOnboarding = false
                        },
                    ) { Text("知道了") }
                }
            }
        }

        // Running job wins the space: the user pressed "generate" and left.
        if (running != null) {
            Spacer(Modifier.height(14.dp))
            AlertCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "后台生成中",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            running + " · " + (runningProgress * 100).toInt() + "%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onCancelRunning) { Text("取消") }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onOpenRunning,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("查看进度") }
            }
        }

        val pending = pendingName
        if (pending != null && running == null) {
            Spacer(Modifier.height(14.dp))
            AlertCard {
                Text(
                    "上次生成未完成",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    pending + " · 已识别 " + pendingDone + " 段",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onResumePending, shape = RoundedCornerShape(10.dp)) {
                        Text("继续")
                    }
                    OutlinedButton(onClick = onDiscardPending, shape = RoundedCornerShape(10.dp)) {
                        Text("放弃")
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Two explicit entries: generate subtitles, or just play.
        Button(
            onClick = onGenerate,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("生成中文字幕", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = onPickVideo,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Filled.Movie, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("播放视频 / 音频")
        }

        // Keep the full line available for long language and model names.
        val summaryStyle = MaterialTheme.typography.bodySmall.copy(
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val summaryBackground = if (MaterialTheme.colorScheme.background.alpha < 1f) {
            Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp)
        } else {
            Modifier
        }
        Column(Modifier.fillMaxWidth().then(summaryBackground).padding(top = 8.dp)) {
            Text(
                "识别 " + languageLabel(language) + " · 强背景音 " +
                    (if (strongBackgroundAudio) "开" else "关") +
                    " · 生成后翻译 " + (if (generateTranslate) "开" else "关"),
                style = summaryStyle,
                modifier = Modifier.fillMaxWidth().clickable { showOptions = true },
            )
            if (translationSummary.isNotBlank()) {
                Text(translationSummary, style = summaryStyle, modifier = Modifier.fillMaxWidth())
            }
            TextButton(
                onClick = { showOptions = true },
                modifier = Modifier.align(Alignment.End).defaultMinSize(minHeight = 48.dp),
            ) {
                Text("生成设置")
            }
        }

        if (continueWatching.isNotEmpty()) {
            Spacer(Modifier.height(26.dp))
            SectionHeader(
                title = "继续观看",
                actionLabel = "历史",
                onAction = onOpenLibrary,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(continueWatching.take(6)) { video ->
                    ContinueWatchingCard(video = video, onClick = { onOpenHistoryVideo(video) })
                }
            }
        }

        Spacer(Modifier.height(26.dp))

        SectionHeader(
            title = "最近字幕",
            actionLabel = if (recentProjects.isEmpty()) null else "全部",
            onAction = onOpenLibrary,
        )
        Spacer(Modifier.height(8.dp))
        if (recentProjects.isEmpty()) {
            EmptyCard(
                title = "还没有生成过字幕",
                hint = "选一个视频或音频，生成后会出现在这里；再次打开直接加载，不用重新识别。",
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(recentProjects.take(6)) { project ->
                    RecentProjectCard(project = project, onClick = { onOpenProject(project) })
                }
            }
        }

        Spacer(Modifier.height(26.dp))

        Text(
            "工具",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolButton(
                icon = Icons.Filled.GraphicEq,
                label = "录制字幕",
                modifier = Modifier.weight(1f),
                onClick = onCaptureAudio,
            )
            ToolButton(
                icon = Icons.Filled.Layers,
                label = "悬浮字幕",
                modifier = Modifier.weight(1f),
                onClick = onOpenOverlay,
            )
            ToolButton(
                icon = Icons.Filled.FolderOpen,
                label = "文件",
                modifier = Modifier.weight(1f),
                onClick = onOpenFiles,
            )
        }

        Spacer(Modifier.height(40.dp))

        if (showOptions) {
            ModalBottomSheet(onDismissRequest = { showOptions = false }) {
                Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                    Text("生成设置", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "识别语言（非中文需要多语言模型）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AsrLanguage.AUTO to "自动",
                            AsrLanguage.ZH to "中文",
                            AsrLanguage.JA to "日语",
                            AsrLanguage.EN to "英语",
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = language == value,
                                onClick = { onLanguageChange(value) },
                                label = { Text(label) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }
                    TextButton(onClick = { showMoreLanguages = !showMoreLanguages }) {
                        Text(if (showMoreLanguages) "收起其他语言" else "更多语言（韩语 / 粤语）")
                    }
                    if (showMoreLanguages) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                AsrLanguage.KO to "韩语",
                                AsrLanguage.YUE to "粤语",
                            ).forEach { (value, label) ->
                                FilterChip(
                                    selected = language == value,
                                    onClick = { onLanguageChange(value) },
                                    label = { Text(label) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("生成后翻译成中文", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (language == AsrLanguage.ZH) {
                                    "识别中文时不需要翻译；关掉只出原文字幕。"
                                } else {
                                    "关掉只保留识别语言的原文字幕，不调用翻译服务。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = generateTranslate,
                            onCheckedChange = onGenerateTranslateChange,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("强背景音模式（实验）", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (strongBackgroundAudio) {
                                    "适合稀疏人声 + 持续 BGM；密集播报可能漏句，字幕时间可能不准。"
                                } else {
                                    "游戏录屏、强 BGM 时可开启；对话为主的视频建议关闭。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = strongBackgroundAudio,
                            onCheckedChange = onStrongBackgroundChange,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = { showOptions = false },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("完成") }
                }
            }
        }
    }
}

@Composable
private fun AlertCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) { content() }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null) {
            TextButton(onClick = onAction, contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    video: LibraryVideo,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .defaultMinSize(minHeight = 92.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                video.name.ifBlank { "视频" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "看到 " + formatWatchPosition(video.positionMs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

private fun formatWatchPosition(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return m.toString() + ":" + s.toString().padStart(2, '0')
}

@Composable
private fun RecentProjectCard(
    project: SavedSubtitleProject,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(220.dp)
            .defaultMinSize(minHeight = 96.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Subtitles,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                project.name.ifBlank { "视频" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            project.cues.size.toString() + " 条字幕 · 已保存",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyCard(title: String, hint: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun languageLabel(language: AsrLanguage): String = when (language) {
    AsrLanguage.AUTO -> "自动"
    AsrLanguage.ZH -> "中文"
    AsrLanguage.JA -> "日语"
    AsrLanguage.EN -> "英语"
    AsrLanguage.KO -> "韩语"
    AsrLanguage.YUE -> "粤语"
    else -> "其他"
}
