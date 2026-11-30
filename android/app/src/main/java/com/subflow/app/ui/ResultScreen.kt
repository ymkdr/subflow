package com.subflow.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.SrtWriter
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitleEditStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(
    title: String,
    cues: List<SubtitleCue>,
    onBack: () -> Unit,
    onOpenOverlay: () -> Unit = {},
) {
    val context = LocalContext.current
    val recognition = remember { RecognitionSettings(context) }
    val scope = rememberCoroutineScope()
    val editKey = "result:" + title
    var editedCues by remember {
        mutableStateOf(SubtitleEditStore.editedFor(editKey, cues) ?: cues)
    }
    var showEditor by remember { mutableStateOf(false) }
    var displayMode by remember { mutableStateOf(SubtitleDisplayMode.TRANSLATION) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        if (uri != null && editedCues.isNotEmpty()) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            SrtWriter.write(editedCues, output, displayMode)
                        } ?: error("无法写入文件")
                    }
                }.onSuccess {
                    Toast.makeText(context, "字幕已导出", Toast.LENGTH_SHORT).show()
                }.onFailure { throwable ->
                    Toast.makeText(context, throwable.message ?: "导出失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("识别结果 · " + editedCues.size + " 条", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showEditor = true }) { Text("编辑") }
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
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(
                            onClick = onOpenOverlay,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        ) { Text("用悬浮字幕播放", style = MaterialTheme.typography.labelMedium) }
                    }
                    Button(onClick = {
                        exportLauncher.launch(SrtWriter.suggestedName(title, displayMode))
                    }) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null)
                        Text("导出 SRT", modifier = Modifier.padding(start = 6.dp))
                    }
                }
                Text(
                    "识别语言：" + recognition.language.displayName +
                        "（在首页或录制页可切换）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleDisplayMode.entries.forEach { mode ->
                        FilterChip(
                            selected = displayMode == mode,
                            onClick = { displayMode = mode },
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
            }
            items(editedCues) { cue ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(Color(0xFF17181C), MaterialTheme.shapes.small)
                        .padding(12.dp),
                ) {
                    Text(
                        formatTime(cue.startMs) + " → " + formatTime(cue.endMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8AB4FF),
                    )
                    Text(
                        cue.displayText(displayMode),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
          }
    }

    if (showEditor) {
        SubtitleEditorSheet(
            cues = editedCues,
            positionMs = 0L,
            initialMode = com.subflow.app.data.SubtitleDisplayMode.TRANSLATION,
            showPlayhead = false,
            onCuesChange = { edited ->
                editedCues = edited
                SubtitleEditStore.save(editKey, cues, edited)
            },
            onDismiss = { showEditor = false },
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
