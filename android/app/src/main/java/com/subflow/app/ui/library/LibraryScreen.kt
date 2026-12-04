package com.subflow.app.ui.library

import com.subflow.app.ui.components.appCard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.library.LibraryData
import com.subflow.app.data.library.LibraryPlaylist
import com.subflow.app.data.library.LibraryVideo
import kotlin.math.roundToInt

private enum class LibrarySection(val label: String) {
    PROJECTS("字幕"),
    PLAYLISTS("列表"),
    FAVORITES("收藏"),
    HISTORY("历史"),
}

/**
 * Media library: saved subtitle projects, editable playlists, favorites and
 * watch history. Playlists can be created, played, reordered by dragging and
 * have items removed; favorites open directly in the player.
 */
@Composable
fun LibraryScreen(
    projects: List<SavedSubtitleProject>,
    library: LibraryData,
    mediaName: (String) -> String,
    onBrowseFiles: () -> Unit,
    onOpenProject: (SavedSubtitleProject) -> Unit,
    onDeleteProject: (SavedSubtitleProject) -> Unit = {},
    onOpenVideo: (LibraryVideo) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onPlayUri: (String, String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onMovePlaylistItem: (String, Int, Int) -> Unit,
    onAddToPlaylistFiles: (String) -> Unit,
    onAddFavoriteFiles: () -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFavorite: (String, String) -> Unit,
    onClearHistory: () -> Unit,
    initialSection: String = "projects",
) {
    var pendingDelete by remember { mutableStateOf<SavedSubtitleProject?>(null) }
    var section by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                "playlists" -> LibrarySection.PLAYLISTS
                "favorites" -> LibrarySection.FAVORITES
                "history" -> LibrarySection.HISTORY
                else -> LibrarySection.PROJECTS
            },
        )
    }
    var managingFavorites by remember { mutableStateOf(false) }
    var chosenFavorites by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val openedPlaylist = library.playlists.firstOrNull { it.id == openedPlaylistId }
    if (openedPlaylist != null) {
        PlaylistDetail(
            playlist = openedPlaylist,
            mediaName = mediaName,
            onBack = { openedPlaylistId = null },
            onPlay = onPlayUri,
            onRemove = { uri -> onRemoveFromPlaylist(openedPlaylist.id, uri) },
            onMove = { from, to -> onMovePlaylistItem(openedPlaylist.id, from, to) },
            onAddFiles = { onAddToPlaylistFiles(openedPlaylist.id) },
            onRename = { name -> onRenamePlaylist(openedPlaylist.id, name) },
            onDelete = { onDeletePlaylist(openedPlaylist.id) },
        )
        return
    }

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
                            onDelete = { pendingDelete = project },
                        )
                    }
                }
            }

            LibrarySection.PLAYLISTS -> {
                OutlinedButton(
                    onClick = { showCreatePlaylist = true },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("新建播放列表")
                }
                Spacer(Modifier.height(10.dp))
                if (library.playlists.isEmpty()) {
                    EmptyBlock(
                        title = "还没有播放列表",
                        hint = "点「新建播放列表」建一个，之后在播放页也能把视频加进来。",
                        action = null,
                        onAction = {},
                    )
                } else {
                    library.playlists.forEach { playlist ->
                        LibraryRow(
                            title = playlist.name,
                            subtitle = playlist.uris.size.toString() + " 个文件",
                            badge = "列表",
                            onClick = { openedPlaylistId = playlist.id },
                        )
                    }
                }
            }

            LibrarySection.FAVORITES -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onAddFavoriteFiles,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("添加收藏")
                    }
                    OutlinedButton(
                        onClick = {
                            managingFavorites = !managingFavorites
                            chosenFavorites = emptySet()
                        },
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (managingFavorites) "完成" else "管理")
                    }
                }
                if (managingFavorites) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = chosenFavorites.isNotEmpty(),
                        onClick = {
                            library.favorites
                                .filter { it.uri in chosenFavorites }
                                .forEach { onRemoveFavorite(it.uri, it.name) }
                            chosenFavorites = emptySet()
                            managingFavorites = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("移除选中 (" + chosenFavorites.size + ")")
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (library.favorites.isEmpty()) {
                    EmptyBlock(
                        title = "还没有收藏",
                        hint = "在文件页或播放页点收藏，条目会出现在这里。",
                        action = null,
                        onAction = {},
                    )
                } else {
                    library.favorites.forEach { favorite ->
                        val name = favorite.name.ifBlank {
                            mediaName(favorite.uri).ifBlank { "视频" }
                        }
                        if (managingFavorites) {
                            val checked = favorite.uri in chosenFavorites
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        chosenFavorites = if (checked) {
                                            chosenFavorites - favorite.uri
                                        } else {
                                            chosenFavorites + favorite.uri
                                        }
                                    }
                                    .appCard(RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        chosenFavorites = if (checked) {
                                            chosenFavorites - favorite.uri
                                        } else {
                                            chosenFavorites + favorite.uri
                                        }
                                    },
                                )
                                Text(
                                    name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        } else {
                            LibraryRow(
                                title = name,
                                subtitle = "已收藏",
                                badge = "收藏",
                                onClick = { onPlayUri(favorite.uri, name) },
                            )
                        }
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

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("新建播放列表") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(newPlaylistName.trim())
                        newPlaylistName = ""
                        showCreatePlaylist = false
                    },
                ) { Text("创建") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("取消") }
            },
        )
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
private fun PlaylistDetail(
    playlist: LibraryPlaylist,
    mediaName: (String) -> String,
    onBack: () -> Unit,
    onPlay: (String, String) -> Unit,
    onRemove: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onAddFiles: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    BackHandler { onBack() }
    var dragIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var showRename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(playlist.name) }
    var showDelete by remember { mutableStateOf(false) }
    val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    playlist.uris.size.toString() + " 个文件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = {
                renameText = playlist.name
                showRename = true
            }) {
                Icon(Icons.Filled.Edit, contentDescription = "重命名")
            }
            IconButton(onClick = { showDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "删除列表")
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAddFiles,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) {
            Text("添加文件")
        }
        Spacer(Modifier.height(10.dp))

        if (playlist.uris.isEmpty()) {
            EmptyBlock(
                title = "列表是空的",
                hint = "在文件页或播放页把这个视频加入列表。",
                action = null,
                onAction = {},
            )
        } else {
            playlist.uris.forEachIndexed { index, uri ->
                val name = mediaName(uri).ifBlank { uri.substringAfterLast('/') }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .graphicsLayer {
                            translationY = if (index == dragIndex) dragOffset else 0f
                        }
                        .appCard(RoundedCornerShape(12.dp))
                        .clickable { onPlay(uri, name) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pointerInput(playlist.uris) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        dragIndex = index
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        dragOffset += amount.y
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        val shift = (dragOffset / rowHeightPx).roundToInt()
                                        if (shift != 0 && dragIndex >= 0) {
                                            val target = (dragIndex + shift)
                                                .coerceIn(0, playlist.uris.lastIndex)
                                            if (target != dragIndex) onMove(dragIndex, target)
                                        }
                                        dragIndex = -1
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        dragIndex = -1
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = "拖动排序",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            name.ifBlank { "视频" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "第 " + (index + 1) + " 个",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onRemove(uri) }) {
                        Icon(Icons.Filled.Close, contentDescription = "从列表移除")
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("重命名列表") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        onRename(renameText.trim())
                        showRename = false
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("取消") }
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除列表？") },
            text = { Text("只删除这个列表，不会删除视频文件或收藏。") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onDelete()
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("取消") }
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
    onDelete: (() -> Unit)? = null,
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
