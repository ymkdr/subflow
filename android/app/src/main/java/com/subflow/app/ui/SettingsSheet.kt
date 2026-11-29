package com.subflow.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitlePosition
import com.subflow.app.data.SubtitleStyle
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onEdit: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("字幕样式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "调整只影响显示，不改字幕文件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))
            SettingSlider(
                title = "文字透明度",
                valueText = ((style.textAlpha * 100).roundToLong()).toString() + "%",
                value = style.textAlpha,
                range = 0.2f..1f,
                onChange = { onStyleChange(style.copy(textAlpha = it)) },
            )
            SettingSlider(
                title = "背景透明度",
                valueText = ((style.backgroundAlpha * 100).roundToLong()).toString() + "%",
                value = style.backgroundAlpha,
                range = 0f..0.9f,
                onChange = { onStyleChange(style.copy(backgroundAlpha = it)) },
            )
            SettingSlider(
                title = "字号",
                valueText = style.fontSizeSp.roundToLong().toString() + " sp",
                value = style.fontSizeSp,
                range = 14f..36f,
                onChange = { onStyleChange(style.copy(fontSizeSp = it)) },
            )
            SettingSlider(
                title = "同步偏移",
                valueText = String.format(Locale.US, "%+.1f s", style.offsetMs / 1000f),
                value = style.offsetMs.toFloat(),
                range = -10_000f..10_000f,
                onChange = { onStyleChange(style.copy(offsetMs = it.roundToLong())) },
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            Text("显示位置", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = style.position == SubtitlePosition.BOTTOM,
                    onClick = { onStyleChange(style.copy(position = SubtitlePosition.BOTTOM)) },
                    label = { Text("底部") },
                )
                FilterChip(
                    selected = style.position == SubtitlePosition.TOP,
                    onClick = { onStyleChange(style.copy(position = SubtitlePosition.TOP)) },
                    label = { Text("顶部") },
                )
            }

            Text("显示内容", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = style.displayMode == SubtitleDisplayMode.TRANSLATION,
                    onClick = { onStyleChange(style.copy(displayMode = SubtitleDisplayMode.TRANSLATION)) },
                    label = { Text("译文") },
                )
                FilterChip(
                    selected = style.displayMode == SubtitleDisplayMode.SOURCE,
                    onClick = { onStyleChange(style.copy(displayMode = SubtitleDisplayMode.SOURCE)) },
                    label = { Text("原文") },
                )
                FilterChip(
                    selected = style.displayMode == SubtitleDisplayMode.BILINGUAL,
                    onClick = { onStyleChange(style.copy(displayMode = SubtitleDisplayMode.BILINGUAL)) },
                    label = { Text("双语") },
                )
            }

            Spacer(Modifier.height(18.dp))
            OutlinedButton(
                onClick = onEdit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("编辑字幕时间 / 文字")
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onStyleChange(SubtitleStyle()) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("恢复默认")
            }
        }
    }
}

@Composable
private fun SettingSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
