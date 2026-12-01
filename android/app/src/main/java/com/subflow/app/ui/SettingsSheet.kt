package com.subflow.app.ui

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.subflow.app.data.SubtitleDisplayMode
import com.subflow.app.data.SubtitlePosition
import com.subflow.app.data.SubtitleStyle
import java.util.Locale
import kotlin.math.roundToLong

@Composable
private fun SettingsBody(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onEdit: () -> Unit,
    speed: Float,
    onSpeedChange: (Float) -> Unit,
    videoDelayMs: Int,
    onVideoDelayChange: (Int) -> Unit,
    compact: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 14.dp else 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("字幕样式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            "调整只影响显示，不改字幕文件。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))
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

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("播放速度", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { option ->
                FilterChip(
                    selected = speed == option,
                    onClick = { onSpeedChange(option) },
                    label = { Text(if (option == 1f) "1.0×" else option.toString() + "×") },
                )
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

        Text("字幕延迟（本视频）", style = MaterialTheme.typography.titleSmall)
        Text(
            String.format(Locale.US, "%+.1f s", videoDelayMs / 1000f) +
                " · 只影响这一个视频，可随时归零",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-500, -100, 100, 500).forEach { delta ->
                OutlinedButton(onClick = { onVideoDelayChange(videoDelayMs + delta) }) {
                    Text(String.format(Locale.US, "%+.1f", delta / 1000f))
                }
            }
            OutlinedButton(onClick = { onVideoDelayChange(0) }) { Text("归零") }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))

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

        Text("显示内容", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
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

        Spacer(Modifier.height(14.dp))
        OutlinedButton(onClick = onEdit, modifier = Modifier.fillMaxWidth()) {
            Text("编辑字幕时间 / 文字")
        }
        Spacer(Modifier.height(6.dp))
        Button(onClick = { onStyleChange(SubtitleStyle()) }, modifier = Modifier.fillMaxWidth()) {
            Text("恢复默认")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onEdit: () -> Unit = {},
    speed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    videoDelayMs: Int = 0,
    onVideoDelayChange: (Int) -> Unit = {},
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        SettingsBody(
            style = style,
            onStyleChange = onStyleChange,
            onEdit = onEdit,
            speed = speed,
            onSpeedChange = onSpeedChange,
            videoDelayMs = videoDelayMs,
            onVideoDelayChange = onVideoDelayChange,
            compact = false,
        )
    }
}

/** Landscape: same right-half panel as "更多", rising from the bottom. */
@Composable
fun SettingsPanel(
    style: SubtitleStyle,
    onStyleChange: (SubtitleStyle) -> Unit,
    onEdit: () -> Unit = {},
    speed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    videoDelayMs: Int = 0,
    onVideoDelayChange: (Int) -> Unit = {},
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            dialogWindow?.let { window ->
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
            onDispose { }
        }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().clickable { onDismiss() })
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(
                    animationSpec = tween(240),
                    initialOffsetY = { it },
                ) + fadeIn(tween(160)),
                modifier = Modifier.align(Alignment.BottomEnd),
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.5f),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
                    tonalElevation = 2.dp,
                ) {
                    Column(Modifier.padding(top = 14.dp)) {
                        SettingsBody(
                            style = style,
                            onStyleChange = onStyleChange,
                            onEdit = onEdit,
                            speed = speed,
                            onSpeedChange = onSpeedChange,
                            videoDelayMs = videoDelayMs,
                            onVideoDelayChange = onVideoDelayChange,
                            compact = true,
                        )
                    }
                }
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
    Column(Modifier.padding(top = 4.dp)) {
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
