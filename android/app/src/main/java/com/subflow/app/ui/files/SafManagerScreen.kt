package com.subflow.app.ui.files

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subflow.app.data.SafFiles
import com.subflow.app.ui.components.appCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * File manager for one SAF-granted folder: create folder, rename, move, delete.
 * The grant is remembered per install; without one we only offer to pick a folder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("subflow_saf", Context.MODE_PRIVATE) }
    var treeUri by remember { mutableStateOf(prefs.getString("tree", "").orEmpty()) }
    var currentDocId by remember { mutableStateOf("") }
    var currentTitle by remember { mutableStateOf("文件夹") }
    var entries by remember { mutableStateOf<List<SafFiles.Entry>>(emptyList()) }
    var reload by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    var renameTarget by remember { mutableStateOf<SafFiles.Entry?>(null) }
    var renameText by remember { mutableStateOf("") }
    var moveTarget by remember { mutableStateOf<SafFiles.Entry?>(null) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            prefs.edit().putString("tree", uri.toString()).apply()
            treeUri = uri.toString()
            currentDocId = ""
            reload++
        }
    }

    LaunchedEffect(treeUri, currentDocId, reload) {
        if (treeUri.isBlank()) {
            entries = emptyList()
            return@LaunchedEffect
        }
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
        if (tree == null) return@LaunchedEffect
        val root = SafFiles.rootDocId(tree) ?: return@LaunchedEffect
        val target = currentDocId.ifBlank { root }
        val list = withContext(Dispatchers.IO) { SafFiles.children(context, tree, target) }
        entries = list.sortedWith(compareByDescending<SafFiles.Entry> { it.isDir }.thenBy { it.name })
        if (currentDocId.isBlank()) currentTitle = "已授权文件夹"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(currentTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
                        val root = tree?.let { SafFiles.rootDocId(it) } ?: ""
                        if (treeUri.isNotBlank() && currentDocId.isNotBlank() && currentDocId != root) {
                            currentDocId = SafFiles.parentOf(currentDocId)
                            reload++
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (treeUri.isNotBlank()) {
                        IconButton(onClick = {
                            newFolderName = ""
                            newFolderOpen = true
                        }) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = "新建文件夹")
                        }
                        TextButton(onClick = { picker.launch(null) }) { Text("换文件夹") }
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
                .padding(horizontal = 16.dp),
        ) {
            if (treeUri.isBlank()) {
                Spacer(Modifier.height(24.dp))
                Text(
                    "还没授权文件夹。授权后可以在这里新建文件夹、重命名、移动和删除文件；" +
                        "授权只对这个文件夹生效，App 看不到别的地方。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = { picker.launch(null) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("授权文件夹") }
                return@Column
            }

            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    message.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(8.dp))
            if (entries.isEmpty()) {
                Text(
                    "这个文件夹是空的。右上角可以新建文件夹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(entries, key = { it.docId }) { entry ->
                    SafRow(
                        entry = entry,
                        onOpen = {
                            if (entry.isDir) {
                                currentDocId = entry.docId
                                currentTitle = entry.name
                                reload++
                            }
                        },
                        onRename = {
                            renameTarget = entry
                            renameText = entry.name
                        },
                        onMove = { moveTarget = entry },
                        onDelete = {
                            val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
                            if (tree != null) {
                                val ok = SafFiles.delete(context, tree, entry.docId)
                                message = if (ok) "已删除：" + entry.name else "删除失败：文件系统拒绝了"
                                reload++
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("重命名") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("新名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = renameTarget
                    renameTarget = null
                    val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
                    if (target != null && tree != null && renameText.isNotBlank()) {
                        val ok = SafFiles.rename(context, tree, target.docId, renameText.trim())
                        message = if (ok) "已重命名" else "重命名失败：文件系统拒绝了"
                        reload++
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("取消") } },
        )
    }

    if (newFolderOpen) {
        AlertDialog(
            onDismissRequest = { newFolderOpen = false },
            title = { Text("新建文件夹") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    label = { Text("名称") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
                    val root = tree?.let { SafFiles.rootDocId(it) } ?: ""
                    val parent = currentDocId.ifBlank { root }
                    newFolderOpen = false
                    if (tree != null && newFolderName.isNotBlank()) {
                        val ok = SafFiles.createFolder(context, tree, parent, newFolderName.trim())
                        message = if (ok) "已新建" else "新建失败：文件系统拒绝了"
                        reload++
                    }
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { newFolderOpen = false }) { Text("取消") } },
        )
    }

    if (moveTarget != null) {
        val tree = runCatching { Uri.parse(treeUri) }.getOrNull()
        val root = tree?.let { SafFiles.rootDocId(it) } ?: ""
        val target = moveTarget
        val folders = remember(moveTarget, reload) {
            if (tree == null) emptyList() else SafFiles.folders(context, tree, root)
        }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("移动到…") },
            text = {
                Column {
                    if (folders.isEmpty()) {
                        Text("没有可用的目标文件夹，先新建一个。")
                    }
                    LazyColumn(modifier = Modifier.height(260.dp)) {
                        items(folders) { (docId, path) ->
                            Text(
                                path,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        moveTarget = null
                                        if (tree != null && target != null) {
                                            val ok = SafFiles.move(context, tree, target.docId, docId)
                                            message = if (ok) "已移动到 " + path else "移动失败：文件系统拒绝了"
                                            reload++
                                        }
                                    }
                                    .padding(vertical = 12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveTarget = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun SafRow(
    entry: SafFiles.Entry,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .appCard(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (entry.isDir) Icons.Filled.Folder else Icons.Filled.Movie,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.size(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.isDir) {
                Text(
                    safFormatSize(entry.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("重命名") }, onClick = { menu = false; onRename() })
                DropdownMenuItem(text = { Text("移动") }, onClick = { menu = false; onMove() })
                DropdownMenuItem(text = { Text("删除") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

private fun safFormatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1_000.0)
    else -> bytes.toString() + " B"
}
