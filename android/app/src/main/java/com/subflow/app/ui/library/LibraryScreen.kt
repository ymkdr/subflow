package com.subflow.app.ui.library

import com.subflow.app.ui.components.appCard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.subflow.app.data.library.LibraryData
import com.subflow.app.data.library.LibraryVideo

private enum class LibrarySection(val label: String) {
    PROJECTS("字幕"),
    PLAYLISTS("列表"),
    FAVORITES("收藏"),
    HISTORY("历史"),
}

/**
 * Media library skeleton (batch 1). Real fingerprinting, folder browsing,
 * file operations and series inference arrive in batch 3 (SF-B48/B49/B50/B54/B55).
 */
@Composable
fun LibraryScreen(
    projects: List<SavedSubtitleProject>,
    library: LibraryData,
    onBrowseFiles: () -> Unit,
    onOpenProject: (SavedSubtitleProject) -> Unit,
    onOpenVideo: (LibraryVideo) -> Unit,
    onClearHistory: () -> Unit,
) {
    var section by remember { mutableStateOf(LibrarySection.PROJECTS) }
    var confirmClearHistory by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            "媒体库",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onBrowseFiles,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("浏览文件（视频 / 音频）")
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibrarySection.entries.forEach { entry ->
                FilterChip(
                    selected = section == entry,
                    onClick = { section = entry },
                    label = { Text(entry.label) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (section) {
            LibrarySection.PROJECTS -> {
                if (projects.isEmpty()) {
                    EmptyBlock(
                        title = "还没有字幕项目",
                        hint = "生成字幕后会自动保存项目，从这里可以直接打开继续看。",
                        action = "浏览文件",
                        onAction = onBrowseFiles,
                    )
                } else {
                    projects.forEach { project ->
                        LibraryRow(
                            title = project.name.ifBlank { "视频" },
                            subtitle = project.cues.size.toString() + " 条字幕 · 已保存项目",
                            badge = "字幕",
                            onClick = { onOpenProject(project) },
                        )
                    }
                }
            }

            LibrarySection.PLAYLISTS -> {
                if (library.playlists.isEmpty()) {
                    EmptyBlock(
                        title = "还没有播放列表",
                        hint = "播放列表会按文件夹和集数自动建；现在先用文件浏览打开。",
                        action = null,
                        onAction = {},
                    )
                } else {
                    library.playlists.forEach { playlist ->
                        LibraryRow(
                            title = playlist.name,
                            subtitle = playlist.uris.size.toString() + " 个文件" +
                                if (playlist.auto) " · 自动识别" else " · 手动",
                            badge = "列表",
                            onClick = {},
                        )
                    }
                }
            }

            LibrarySection.FAVORITES -> {
                if (library.favorites.isEmpty()) {
                    EmptyBlock(
                        title = "还没有收藏",
                        hint = "在文件页的 ⋮ 菜单里收藏；收藏不参与自动清理。",
                        action = null,
                        onAction = {},
                    )
                } else {
                    library.favorites.forEach { favorite ->
                        LibraryRow(
                            title = favorite.name.ifBlank { "视频" },
                            subtitle = "已收藏 · 不参与自动清理",
                            badge = "收藏",
                            onClick = {},
                        )
                    }
                }
            }

            LibrarySection.HISTORY -> {
                if (library.history.isEmpty()) {
                    EmptyBlock(
                        title = "历史是空的",
                        hint = "打开任意视频后，这里会记录最近打开的文件（只存元数据，不复制视频）。",
                        action = null,
                        onAction = {},
                    )
                } else {
                    library.history.forEach { video ->
                        LibraryRow(
                            title = video.name.ifBlank { "视频" },
                            subtitle = "最近打开 · 可继续播放",
                            badge = "历史",
                            onClick = { onOpenVideo(video) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { confirmClearHistory = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("清空历史")
                    }
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("清空观看历史？") },
            text = { Text("只删除观看记录，不会删除视频文件或字幕项目。") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    confirmClearHistory = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearHistory = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun LibraryRow(
    title: String,
    subtitle: String,
    badge: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { onClick() }
            .appCard(RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun EmptyBlock(
    title: String,
    hint: String,
    action: String?,
    onAction: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(16.dp))
            .padding(20.dp),
    ) {
        Icon(
            Icons.Filled.CreateNewFolder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onAction) { Text(action) }
        }
    }
}