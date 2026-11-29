package com.subflow.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subflow.app.data.GlossaryStore
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.TranslationClient
import com.subflow.app.data.TranslationRequest
import com.subflow.app.data.TranslationSettings
import kotlinx.coroutines.launch

/**
 * Translates the loaded cues with the provider configured in settings.
 * The dialog only reports progress; provider/key live in SettingsScreen.
 */
@Composable
fun TranslateDialog(
    cues: List<SubtitleCue>,
    onDismiss: () -> Unit,
    onTranslated: (List<SubtitleCue>) -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { TranslationSettings(context) }
    val glossary = remember { GlossaryStore(context).terms() }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0 to cues.size) }
    val scope = rememberCoroutineScope()

    val preset = settings.preset()
    val model = settings.effectiveModel()
    val keyMissing = preset.requiresKey && settings.apiKey().isBlank()

    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text("翻译为中文") },
        text = {
            Column {
                Text(
                    "服务：" + preset.displayName + " · 模型：" + model,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "只发送字幕文本，不上传视频或音频。需要改名或换服务请回首页 → 右上角齿轮。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (keyMissing) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "还没有填写 API Key：请先到 首页 → 齿轮 → 翻译设置。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (running) {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "已翻译 " + progress.first + " / " + progress.second + " 条",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                val message = error
                if (message != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !running && !keyMissing && cues.isNotEmpty(),
                onClick = {
                    running = true
                    error = null
                    scope.launch {
                        runCatching {
                            TranslationClient().translate(
                                texts = cues.map { it.text },
                                request = TranslationRequest(
                                    baseUrl = settings.effectiveBaseUrl(),
                                    model = model,
                                    apiKey = settings.apiKey(),
                                    glossary = glossary,
                                    autoGlossary = settings.autoGlossary,
                                ),
                            ) { done, total -> progress = done to total }
                        }.onSuccess { result ->
                            running = false
                            if (result.failedBatches > 0) {
                                error = "有 " + result.failedBatches + " 批翻译失败，这些字幕保留原文"
                            }
                            val translated = cues.mapIndexed { index, cue ->
                                val line = result.translations.getOrNull(index)
                                if (line.isNullOrBlank()) cue else cue.copy(translation = line)
                            }
                            onTranslated(translated)
                        }.onFailure { throwable ->
                            running = false
                            error = throwable.message ?: "翻译失败"
                        }
                    }
                },
            ) {
                Text(if (running) "翻译中…" else "开始翻译")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) {
                Text("取消")
            }
        },
    )
}
