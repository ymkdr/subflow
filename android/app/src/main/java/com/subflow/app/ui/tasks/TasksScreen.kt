package com.subflow.app.ui.tasks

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subflow.app.data.SavedSubtitleProject

/**
 * Task center (batch 2). Rows carry a chevron and an explicit action verb so
 * they read as tappable; the saved list collapses after 3 entries.
 */
@Composable
fun TasksScreen(
    runningStage: String?,
    runningProgress: Float,
    onOpenRunning: () -> Unit,
    onCancelRunning: () -> Unit,
    pendingName: String?,
    pendingDone: Int,
    onResumePending: () -> Unit,
    onDiscardPending: () -> Unit,
    projects: List<SavedSubtitleProject>,
    onOpenProject: (SavedSubtitleProject) -> Unit,
    onDeleteProject: (SavedSubtitleProject) -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<SavedSubtitleProject?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Text(
            "任务",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(14.dp))

        val stage = runningStage
        val pending = pendingName
        if (stage == null && pending == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .appCard(RoundedCornerShape(16.dp))
                    .padding(18.dp),
            ) {
                Icon(
                    Icons.Filled.TaskAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "没有进行中的任务",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "在首页选视频后，进度、断点和失败原因都会出现在这里。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (stage != null) {
            CardBlock(title = "生成中") {
                Text(
                    stage + " · " + (runningProgress * 100).toInt() + "%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenRunning) { Text("查看进度") }
                    TextButton(onClick = onCancelRunning) { Text("取消") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (pending != null && stage == null) {
            CardBlock(title = "上次生成未完成") {
                Text(
                    pending + " · 已识别 " + pendingDone + " 段",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onResumePending) { Text("继续") }
                    OutlinedButton(onClick = onDiscardPending) { Text("放弃") }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (projects.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "已保存字幕",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    projects.size.toString() + " 个",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))

            val shown = if (expanded) projects else projects.take(3)
            shown.forEach { project ->
                val sourceAvailable = rememberProjectAvailable(project.uri)
                TaskRow(
                    title = project.name.ifBlank { "视频" },
                    subtitle = project.cues.size.toString() + " 条字幕" +
                        if (sourceAvailable) "" else " · 源不可访问",
                    action = "继续编辑",
                    onClick = { onOpenProject(project) },
                    onDelete = { pendingDelete = project },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (projects.size > 3) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        if (expanded) "收起" else "展开全部（" + projects.size + "）",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }

    val deleting = pendingDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除字幕项目？") },
            text = {
                Text(
                    "会删除「" + deleting.name.ifBlank { "这个视频" } + "」在本机保存的 " +
                        deleting.cues.size + " 条字幕。视频文件不会动，删除后无法恢复。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProject(deleting)
                        pendingDelete = null
                    },
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

/** B48: a project can outlive its video (moved, deleted, private album). */
@Composable
private fun rememberProjectAvailable(uri: String): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state = androidx.compose.runtime.produceState(initialValue = true, key1 = uri) {
        val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(android.net.Uri.parse(uri), "r")
                    ?.use { }
                true
            }.getOrDefault(false)
        }
        value = ok
    }
    return state.value
}

@Composable
private fun TaskRow(
    title: String,
    subtitle: String,
    action: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Subtitles,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            action,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "删除字幕项目",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CardBlock(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
}