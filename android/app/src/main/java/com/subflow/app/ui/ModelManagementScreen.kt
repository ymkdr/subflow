package com.subflow.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.ModelCatalog
import com.subflow.app.data.ModelDownloader
import com.subflow.app.data.ModelManager
import com.subflow.app.data.ModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * SF-505-adjacent housekeeping: see what models occupy disk, download the
 * optional ones on demand, or delete a model you no longer need.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelManagementScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val models = remember { ModelCatalog.all.filter { it.available } }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var sizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var downloading by remember { mutableStateOf<Set<String>>(emptySet()) }
    var progress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var pendingDelete by remember { mutableStateOf<ModelSpec?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val generation by GenerationHub.status.collectAsState()
    val generating = generation is GenerationStatus.Running

    fun refresh() {
        sizes = models.associate { spec ->
            spec.id to ModelManager.usedBytes(context, spec)
        }.filterValues { it > 0L }
    }

    LaunchedEffect(Unit) { refresh() }

    fun deleteModel(spec: ModelSpec) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { ModelManager.delete(context, spec) }
            message = if (ok) spec.displayName + " 已删除" else "删除失败"
            refresh()
        }
    }

    fun downloadModel(spec: ModelSpec) {
        if (spec.id in downloading) return
        downloading = downloading + spec.id
        progress = progress + (spec.id to 0f)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ModelDownloader.install(context, spec) { value ->
                        mainHandler.post { progress = progress + (spec.id to value) }
                    }
                }
            }
            downloading = downloading - spec.id
            progress = progress - spec.id
            result.onSuccess {
                message = spec.displayName + " 已安装"
                refresh()
            }.onFailure {
                message = it.message ?: "下载失败，请检查网络"
            }
        }
    }

    val total = sizes.values.sum()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("模型管理") },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "模型都不在安装包里：识别模型由生成页按需下载，实时字幕模型在录制页按需下载。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "当前占用：" + formatMb(total),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFF8AB4FF),
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                )
            }

            items(models) { spec ->
                val used = sizes[spec.id] ?: 0L
                val installed = used > 0L
                val busy = spec.id in downloading
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF17181C)),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    spec.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                )
                                Text(
                                    modelUsage(spec) + " · " + spec.sizeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    if (installed) "已安装 · 实际 " + formatMb(used) else "未安装",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (installed) Color(0xFF7BD88F) else Color(0xFFFFB4AB),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (busy) {
                            Text(
                                "下载中 " + ((progress[spec.id] ?: 0f) * 100).toInt() + "%",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8AB4FF),
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!installed) {
                                    Button(
                                        onClick = { downloadModel(spec) },
                                        enabled = downloading.isEmpty(),
                                        shape = RoundedCornerShape(10.dp),
                                    ) { Text("下载（" + spec.sizeLabel + "）") }
                                } else {
                                    OutlinedButton(
                                        onClick = { pendingDelete = spec },
                                        enabled = !generating && downloading.isEmpty(),
                                        shape = RoundedCornerShape(10.dp),
                                    ) { Text("删除") }
                                }
                            }
                            if (installed && generating) {
                                Text(
                                    "生成任务运行中，结束前不能删除模型。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            val text = message
            if (text != null) {
                item {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8AB4FF),
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    val pending = pendingDelete
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除 " + pending.displayName + "？") },
            text = {
                Text(
                    "会释放约 " + formatMb(sizes[pending.id] ?: 0L) +
                        "；下次使用需要重新下载。字幕项目和导出文件不受影响。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    deleteModel(pending)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}

private fun modelUsage(spec: ModelSpec): String = when (spec.id) {
    "paraformer-zh" -> "中文批量识别"
    "sensevoice-small" -> "日/英/韩/粤 批量识别"
    "streaming-zipformer-zh-14m" -> "中文实时字幕"
    "streaming-zipformer-multilingual" -> "日/英实时字幕"
    else -> "识别与字幕"
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    return String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}
