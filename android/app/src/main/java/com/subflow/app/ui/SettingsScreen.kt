package com.subflow.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subflow.app.data.GlossaryStore
import com.subflow.app.data.GlossaryTerm
import com.subflow.app.data.TranslationClient
import com.subflow.app.data.TranslationPresets
import com.subflow.app.data.TranslationRequest
import com.subflow.app.data.TranslationSettings
import kotlinx.coroutines.launch

/**
 * Translation provider settings.
 *
 * Everything here is optional until the user actually translates: the app
 * keeps working as a subtitle generator without any key.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { TranslationSettings(context) }
    val glossaryStore = remember { GlossaryStore(context) }
    val scope = rememberCoroutineScope()

    var presetId by remember { mutableStateOf(settings.presetId) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var model by remember { mutableStateOf(settings.model) }
    var key by remember { mutableStateOf(settings.apiKey()) }
    var saveKey by remember { mutableStateOf(settings.saveKeyOnDevice) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var glossary by remember { mutableStateOf(glossaryStore.terms()) }
    var newSource by remember { mutableStateOf("") }
    var newTarget by remember { mutableStateOf("") }

    val preset = TranslationPresets.byId(presetId)

    fun persist() {
        settings.presetId = presetId
        settings.baseUrl = baseUrl
        settings.model = model
        settings.saveKeyOnDevice = saveKey
        settings.setApiKey(key)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("翻译设置") },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text(
                "选一个服务，填 Key 就能用。只有字幕文本会发给它，视频和音频不会上传。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TranslationPresets.all.forEach { candidate ->
                    FilterChip(
                        selected = candidate.id == presetId,
                        onClick = {
                            presetId = candidate.id
                            baseUrl = ""
                            model = ""
                            message = null
                        },
                        label = { Text(candidate.displayName) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            if (preset.hint.isNotBlank()) {
                Text(
                    preset.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                placeholder = { Text(preset.baseUrl.ifBlank { "https://…/v1" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("模型名") },
                placeholder = { Text(preset.defaultModel.ifBlank { "deepseek-flash" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("API Key") },
                placeholder = { Text(if (preset.requiresKey) "sk-…" else "本地服务通常不需要") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = saveKey, onCheckedChange = { saveKey = it })
                Text("把 Key 保存在本机", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "默认只放在内存里，关掉 App 就没了；勾选后写入本机存储，请自行评估风险。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    persist()
                    messageIsError = false
                    message = "已保存"
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存") }

            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                enabled = !testing,
                onClick = {
                    persist()
                    testing = true
                    message = null
                    scope.launch {
                        val result = runCatching {
                            TranslationClient().translate(
                                texts = listOf("Hello, this is a connection test."),
                                request = TranslationRequest(
                                    baseUrl = settings.effectiveBaseUrl(),
                                    model = settings.effectiveModel(),
                                    apiKey = settings.apiKey(),
                                ),
                            )
                        }
                        testing = false
                        result.onSuccess { r ->
                            val line = r.translations.firstOrNull()
                            messageIsError = line.isNullOrBlank()
                            message = if (line.isNullOrBlank()) {
                                "连接成功，但没有返回译文（检查模型名）"
                            } else {
                                "连接成功：" + line
                            }
                        }.onFailure { t ->
                            messageIsError = true
                            message = t.message ?: "连接失败"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (testing) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp).padding(end = 8.dp))
                        Text("正在测试…")
                    }
                } else {
                    Text("测试连接")
                }
            }

            val text = message
            if (text != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (messageIsError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            Text("术语表（可选）", style = MaterialTheme.typography.titleSmall)
            Text(
                "翻译时强制使用这些译名，适合人名、地名、组织名。只保存在本机。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = newSource,
                onValueChange = { newSource = it },
                label = { Text("原文，例如 Kubera") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = newTarget,
                onValueChange = { newTarget = it },
                label = { Text("译文，例如 库贝拉") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Button(
                enabled = newSource.isNotBlank() && newTarget.isNotBlank(),
                onClick = {
                    val term = GlossaryTerm(newSource.trim(), newTarget.trim())
                    glossary = (glossary.filterNot {
                        it.source.equals(term.source, ignoreCase = true)
                    } + term)
                    glossaryStore.save(glossary)
                    newSource = ""
                    newTarget = ""
                    messageIsError = false
                    message = "术语已保存"
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("添加术语") }

            if (glossary.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                glossary.forEach { term ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            term.source + " → " + term.target,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = {
                            glossary = glossary.filterNot { it.source == term.source }
                            glossaryStore.save(glossary)
                        }) { Text("删除") }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}
