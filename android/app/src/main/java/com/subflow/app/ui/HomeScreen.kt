package com.subflow.app.ui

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.SavedSubtitleProject

@Composable
fun HomeScreen(
    onPickVideo: () -> Unit,
    onGenerate: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenOverlay: () -> Unit = {},
    onCaptureAudio: () -> Unit = {},
    language: AsrLanguage = AsrLanguage.AUTO,
    onLanguageChange: (AsrLanguage) -> Unit = {},
    strongBackgroundAudio: Boolean = false,
    onStrongBackgroundChange: (Boolean) -> Unit = {},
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
    scrollState: ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF111827), Color(0xFF0E0E10)),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(56.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SubFlow",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = "翻译设置",
                    tint = Color(0xFFBFC4CF),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "给无字幕视频加上可调透明度的中文浮层",
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFFBFC4CF),
        )

        Spacer(Modifier.height(36.dp))

        Button(
            onClick = onPickVideo,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 58.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("选择本地视频", style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "支持系统可解码的 MP4 / MKV / WebM 等格式；字幕支持 SRT。",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF9AA1AE),
        )

        val running = runningStage
        if (running != null) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17181C), RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Text(
                    "后台生成中",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    running + " · " + (runningProgress * 100).toInt() + "%",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBFC4CF),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onOpenRunning,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("查看进度")
                    }
                    TextButton(onClick = onCancelRunning) {
                        Text("取消")
                    }
                }
            }
        }

        val pending = pendingName
        // While a job is running, an older "上次未完成" checkpoint is confusing:
        // hide it until the current job leaves the Running state.
        if (pending != null && running == null) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF17181C), RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Text(
                    "上次生成未完成",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    pending + " · 已识别 " + pendingDone + " 段",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBFC4CF),
                )
                Spacer(Modifier.height(8.dp))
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

        if (recentProjects.isNotEmpty() && running == null) {
            Spacer(Modifier.height(12.dp))
            Text(
                "最近字幕",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            recentProjects.take(3).forEach { project ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onOpenProject(project) }
                        .background(Color(0xFF17181C), RoundedCornerShape(10.dp))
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
                            project.cues.size.toString() + " 条字幕 · 已保存",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF9AA1AE),
                        )
                    }
                    Text("打开", style = MaterialTheme.typography.labelMedium, color = Color(0xFF8AB4FF))
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = "识别语言（非中文需要多语言模型）",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF9AA1AE),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "强背景音模式（实验）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
                Text(
                    if (strongBackgroundAudio) {
                        "适合稀疏人声 + 持续 BGM；密集播报可能漏句，字幕时间可能不准。"
                    } else {
                        "游戏录屏、强 BGM 时可开启；对话为主的视频建议关闭。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9AA1AE),
                )
            }
            Switch(
                checked = strongBackgroundAudio,
                onCheckedChange = onStrongBackgroundChange,
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onGenerate,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("生成中文字幕（本地）", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "使用本地" + com.subflow.app.data.ModelSelection.sizeHint(language) +
                "；首次需要下载，之后完全离线。",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF9AA1AE),
        )
        if (translationSummary.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = translationSummary,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF8AB4FF),
            )
        }

        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = onCaptureAudio,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Filled.GraphicEq, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("录制其他 App 的声音（实验）", style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onOpenOverlay,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Filled.Layers, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("悬浮字幕：看其他 App 的视频", style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(Modifier.height(32.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF17181C)),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "当前版本能做什么",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Spacer(Modifier.height(14.dp))
                FeatureRow(Icons.Filled.Movie, "本地播放", "Media3 硬件解码，播放进度精确到毫秒")
                Spacer(Modifier.height(12.dp))
                FeatureRow(Icons.Filled.Subtitles, "SRT 浮层", "字号、文字透明度、背景透明度、位置、±10 秒偏移")
                Spacer(Modifier.height(12.dp))
                FeatureRow(Icons.Filled.PlayArrow, "DeepSeek 翻译", "导入源字幕后可逐条翻译成中文，保留原时间轴")
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = "工作流建议：先用桌面 P0 脚本生成 .zh.srt，再在这里导入播放；手机端离线 ASR 是下一个里程碑。",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF9AA1AE),
        )

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun FeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = Color(0xFF8AB4FF))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = Color(0xFF9AA1AE), style = MaterialTheme.typography.bodySmall)
        }
    }
}