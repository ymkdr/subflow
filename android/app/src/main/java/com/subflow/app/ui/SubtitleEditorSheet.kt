package com.subflow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitleTiming
import java.util.Locale

/**
 * SF-302 first slice: time alignment and text correction while the video is
 * paused on the frame the user wants to align.
 *
 * Edits are pushed to the player immediately and also kept in
 * [com.subflow.app.data.SubtitleEditStore] for the current session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleEditorSheet(
    cues: List<SubtitleCue>,
    positionMs: Long,
    initialMode: SubtitleDisplayMode = SubtitleDisplayMode.TRANSLATION,
    showPlayhead: Boolean = true,
    onCuesChange: (List<SubtitleCue>) -> Unit,
    onDismiss: () -> Unit,
) {
    var edited by remember { mutableStateOf(cues) }
    var selected by remember { mutableIntStateOf(0) }
    var mode by remember { mutableStateOf(initialMode) }

    fun apply(next: List<SubtitleCue>) {
        edited = next
        onCuesChange(next)
    }

    fun updateSelected(next: SubtitleCue) {
        if (selected !in edited.indices) return
        val copy = edited.toMutableList()
        copy[selected] = next
        apply(copy)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight(0.92f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "编辑字幕",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "调整会写入导出的 SRT；播放偏移仍在「字幕设置」里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onDismiss) { Text("完成") }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = mode == SubtitleDisplayMode.SOURCE,
                    onClick = { mode = SubtitleDisplayMode.SOURCE },
                    label = { Text("原文") },
                )
                FilterChip(
                    selected = mode == SubtitleDisplayMode.TRANSLATION,
                    onClick = { mode = SubtitleDisplayMode.TRANSLATION },
                    label = { Text("译文") },
                )
                FilterChip(
                    selected = mode == SubtitleDisplayMode.BILINGUAL,
                    onClick = { mode = SubtitleDisplayMode.BILINGUAL },
                    label = { Text("双语") },
                )
            }

            Text("整体平移", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ShiftButton("-0.5s") { apply(SubtitleTiming.shiftAll(edited, -500)) }
                ShiftButton("-0.1s") { apply(SubtitleTiming.shiftAll(edited, -100)) }
                ShiftButton("+0.1s") { apply(SubtitleTiming.shiftAll(edited, 100)) }
                ShiftButton("+0.5s") { apply(SubtitleTiming.shiftAll(edited, 500)) }
            }

            val cue = edited.getOrNull(selected)
            if (cue != null) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF17181C), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                ) {
                    Text(
                        "第 " + (selected + 1) + " 条 · " + clock(cue.startMs) + " → " + clock(cue.endMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF8AB4FF),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShiftButton("起点 -50") { updateSelected(SubtitleTiming.shiftStart(cue, -50)) }
                        ShiftButton("起点 +50") { updateSelected(SubtitleTiming.shiftStart(cue, 50)) }
                        if (showPlayhead) {
                            ShiftButton("起点=画面") {
                                updateSelected(SubtitleTiming.startAt(cue, positionMs))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ShiftButton("终点 -50") { updateSelected(SubtitleTiming.shiftEnd(cue, -50)) }
                        ShiftButton("终点 +50") { updateSelected(SubtitleTiming.shiftEnd(cue, 50)) }
                        if (showPlayhead) {
                            ShiftButton("终点=画面") {
                                updateSelected(SubtitleTiming.endAt(cue, positionMs))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = cue.text,
                        onValueChange = { value -> updateSelected(cue.copy(text = value)) },
                        label = { Text("原文") },
                        minLines = 1,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (cue.translation != null || mode != SubtitleDisplayMode.SOURCE) {
                        OutlinedTextField(
                            value = cue.translation.orEmpty(),
                            onValueChange = { value ->
                                updateSelected(
                                    cue.copy(translation = value.takeIf { it.isNotBlank() }),
                                )
                            },
                            label = { Text("译文（播放时显示）") },
                            minLines = 1,
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (showPlayhead) {
                        val split = SubtitleTiming.splitAt(cue, positionMs)
                        if (split != null) {
                            TextButton(onClick = {
                                val copy = edited.toMutableList()
                                copy[selected] = split.first
                                copy.add(selected + 1, split.second)
                                apply(copy)
                            }) { Text("在画面拆分") }
                        }
                    }
                    if (selected < edited.lastIndex) {
                        TextButton(onClick = {
                            val next = edited[selected + 1]
                            val merged = SubtitleTiming.mergeWithNext(cue, next)
                            val copy = edited.toMutableList()
                            copy[selected] = merged
                            copy.removeAt(selected + 1)
                            apply(copy)
                        }) { Text("与下一条合并") }
                    }
                }
            } else {
                Text(
                    "点下面任意一条字幕开始调整。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(8.dp))
            Text("全部字幕", style = MaterialTheme.typography.titleSmall)
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(edited) { index, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { selected = index }
                            .background(
                                if (index == selected) Color(0xFF24324A) else Color.Transparent,
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                (index + 1).toString() + ". " + clock(item.startMs) + " → " + clock(item.endMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (index == selected) Color(0xFF8AB4FF)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                item.displayText(mode),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

private fun clock(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    val totalSeconds = safe / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val millis = safe % 1000
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    } else {
        String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
    }
}