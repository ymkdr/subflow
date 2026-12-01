package com.subflow.app.ui.settings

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import com.subflow.app.data.BackdropHub
import com.subflow.app.data.BackdropSettings
import com.subflow.app.data.ImageTone
import com.subflow.app.data.LocalImage
import com.subflow.app.data.MediaLibrary
import com.subflow.app.ui.rememberAppImageLoader
import coil.compose.AsyncImage
import java.io.File
import com.subflow.app.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.background
import kotlinx.coroutines.withContext
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.ModelSelection
import com.subflow.app.data.PlayerStateStore
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.TranslationClient
import com.subflow.app.data.TranslationPresets
import com.subflow.app.data.TranslationRequest
import com.subflow.app.data.TranslationSettings
import com.subflow.app.data.VadMode
import kotlinx.coroutines.launch

/**
 * Settings, layer 1 (SF-B52, batch 1).
 *
 * Only group entries live here. API keys, model names and debug switches are
 * pushed one level down so the first screen stays a table of contents.
 */
@Composable
fun SettingsHomeScreen(
    appearanceSummary: String,
    translationSummary: String,
    languageSummary: String,
    subtitleSummary: String,
    playbackSummary: String,
    storageSummary: String,
    onOpenAppearance: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenSubtitle: () -> Unit,
    onOpenPlayback: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            "设置",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(14.dp))

        GroupRow(Icons.Filled.WbSunny, "外观", appearanceSummary, onOpenAppearance)
        GroupRow(Icons.Filled.Translate, "翻译", translationSummary, onOpenTranslate)
        GroupRow(Icons.Filled.Language, "识别与语言", languageSummary, onOpenLanguage)
        GroupRow(Icons.Filled.Subtitles, "字幕与悬浮窗", subtitleSummary, onOpenSubtitle)
        GroupRow(Icons.Filled.PlayArrow, "播放", playbackSummary, onOpenPlayback)
        GroupRow(Icons.Filled.Storage, "存储与模型", storageSummary, onOpenStorage)
        GroupRow(Icons.Filled.Info, "关于与诊断", "版本 · 隐私 · 开源许可", onOpenAbout)
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun GroupRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .padding(bottom = 8.dp)
            .appCard(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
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
            content()
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun InfoRow(title: String, value: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .defaultMinSize(minHeight = 52.dp)
            .appCard(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 外观（SF-B57）
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    onBack: () -> Unit,
    mode: ThemeMode,
    onModeChange: (ThemeMode) -> Unit,
) {
    SettingsPage(title = "外观", onBack = onBack) {
        Text("主题", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { candidate ->
                FilterChip(
                    selected = mode == candidate,
                    onClick = { onModeChange(candidate) },
                    label = { Text(candidate.label) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "跟随系统会随手机的深色开关自动切换；播放页始终使用深色，避免画面周围发白。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(26.dp))
        Text("自定义背景", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))

        val context = LocalContext.current
        val store = remember { BackdropSettings(context) }
        val backdrop by BackdropHub.state.collectAsState()
        val scope = rememberCoroutineScope()
        val imageLoader = rememberAppImageLoader()
        var showPicker by remember { mutableStateOf(false) }
        var imageGranted by remember { mutableStateOf(MediaLibrary.hasImagePermission(context)) }
        var images by remember { mutableStateOf<List<LocalImage>>(emptyList()) }
        var loadingImages by remember { mutableStateOf(false) }
        val imagePermission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { result -> imageGranted = result.values.all { it } }

        LaunchedEffect(showPicker, imageGranted) {
            if (showPicker && imageGranted) {
                loadingImages = true
                images = withContext(Dispatchers.IO) { MediaLibrary.queryImages(context) }
                loadingImages = false
            }
        }

        Text(
            "支持静态图片和 GIF/动态 WebP。跟随系统时按图片明暗自动选深浅文字；也可以在上面手动选深色/浅色，始终加遮罩保证可读。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showPicker = true }) {
                Text(if (backdrop.active) "更换背景" else "选择背景图片")
            }
            if (backdrop.active) {
                TextButton(onClick = { store.clear() }) { Text("移除") }
            }
        }
        if (backdrop.active) {
            Spacer(Modifier.height(10.dp))
            Text(
                "模糊 " + backdrop.blur.toInt() + " dp",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = backdrop.blur,
                onValueChange = { value -> store.update(backdrop.copy(blur = value)) },
                valueRange = 0f..25f,
                steps = 24,
            )
        }

        if (showPicker) {
            ModalBottomSheet(onDismissRequest = { showPicker = false }) {
                Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                    Text("选择背景图片", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "只在本机读取相册，不经过系统文件管理器；选中后会复制一份到 App 内，换掉相册原图也不影响。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!imageGranted) {
                        OutlinedButton(
                            onClick = {
                                imagePermission.launch(MediaLibrary.requiredImagePermissions())
                            },
                        ) { Text("允许读取图片") }
                    } else if (loadingImages) {
                        Text("正在读取相册…", style = MaterialTheme.typography.bodySmall)
                    } else if (images.isEmpty()) {
                        Text(
                            "相册里没有图片。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxWidth().height(420.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(images, key = { it.uri.toString() }) { image ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            scope.launch {
                                                val target = File(context.filesDir, "backdrop_custom")
                                                val copied = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        context.contentResolver
                                                            .openInputStream(image.uri)?.use { input ->
                                                                target.outputStream().use { output ->
                                                                    input.copyTo(output)
                                                                }
                                                            } != null
                                                    }.getOrDefault(false)
                                                }
                                                if (copied) {
                                                    val dark = withContext(Dispatchers.IO) {
                                                        ImageTone.isDark(context, android.net.Uri.fromFile(target))
                                                    }
                                                    store.update(
                                                        store.state().copy(
                                                            uri = android.net.Uri.fromFile(target).toString(),
                                                            dark = dark,
                                                        ),
                                                    )
                                                    showPicker = false
                                                }
                                            }
                                        },
                                ) {
                                    AsyncImage(
                                        model = image.uri,
                                        imageLoader = imageLoader,
                                        contentDescription = image.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 翻译服务
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateSettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { TranslationSettings(context) }
    val scope = rememberCoroutineScope()

    var presetId by remember { mutableStateOf(settings.presetId) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var model by remember { mutableStateOf(settings.model) }
    var key by remember { mutableStateOf(settings.apiKey()) }
    var saveKey by remember { mutableStateOf(settings.saveKeyOnDevice) }
    var autoGlossary by remember { mutableStateOf(settings.autoGlossary) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    val preset = TranslationPresets.byId(presetId)

    fun persist() {
        settings.presetId = presetId
        settings.baseUrl = baseUrl
        settings.model = model
        settings.saveKeyOnDevice = saveKey
        settings.autoGlossary = autoGlossary
        settings.setApiKey(key)
    }

    SettingsPage(title = "翻译", onBack = onBack) {
        Text(
            "内置离线翻译在批次 5 提供：不填 Key 也能出中文，质量一般；这里配置的是大模型（质量更好）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        Text("服务商", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saveKey, onCheckedChange = { saveKey = it })
            Text("把 Key 保存在本机", style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = autoGlossary, onCheckedChange = { autoGlossary = it })
            Text("自动提取术语（多一次模型调用）", style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "只有字幕文本会发给服务商，视频和音频不会上传。默认只放内存，关掉 App 就没了。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))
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
                Row(verticalAlignment = Alignment.CenterVertically) {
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
    }
}

// ---------------------------------------------------------------------------
// 识别与语言
// ---------------------------------------------------------------------------

@Composable
fun LanguageSettingsScreen(
    onBack: () -> Unit,
    language: AsrLanguage,
    onLanguageChange: (AsrLanguage) -> Unit,
    strongBackgroundAudio: Boolean,
    onStrongBackgroundChange: (Boolean) -> Unit,
    onOpenModels: () -> Unit,
) {
    SettingsPage(title = "识别与语言", onBack = onBack) {
        Text("识别语言", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                AsrLanguage.AUTO to "自动",
                AsrLanguage.ZH to "中文",
                AsrLanguage.JA to "日语",
                AsrLanguage.EN to "英语",
            ).forEach { (value, label) ->
                FilterChip(
                    selected = language == value,
                    onClick = { onLanguageChange(value) },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "非中文需要多语言模型（约 228 MB）；中文可用中文模型（约 78 MB）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("强背景音模式（实验）", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (strongBackgroundAudio) {
                        "适合稀疏人声 + 持续 BGM；密集播报可能漏句。"
                    } else {
                        "游戏录屏、强 BGM 时可开启；对话为主的视频建议关闭。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = strongBackgroundAudio, onCheckedChange = onStrongBackgroundChange)
        }
        Spacer(Modifier.height(16.dp))
        InfoRow("模型管理", ModelSelection.sizeHint(language).removePrefix("模型 · "), onOpenModels)
        InfoRow("实时字幕模型", "批次 4 提供入口")
    }
}

// ---------------------------------------------------------------------------
// 字幕与悬浮窗
// ---------------------------------------------------------------------------

@Composable
fun SubtitleSettingsScreen(
    onBack: () -> Unit,
    onOpenOverlay: () -> Unit,
) {
    SettingsPage(title = "字幕与悬浮窗", onBack = onBack) {
        InfoRow("悬浮字幕（其他 App 上层显示）", "进入", onOpenOverlay)
        Spacer(Modifier.height(10.dp))
        Text(
            "对时（±0.1 / ±0.5 秒、±1 分）在悬浮字幕页和通知栏里调，这里只是入口，不重复放控件。" +
                "字幕字号、颜色、透明度、位置和 ±10 秒偏移目前在播放页齿轮里调整；批次 4 会收敛到播放器内并按视频记忆。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// 播放（批次 4 填充）
// ---------------------------------------------------------------------------

@Composable
fun PlaybackSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PlayerStateStore(context) }
    var backgroundPlayback by remember { mutableStateOf(store.backgroundPlayback) }

    SettingsPage(title = "播放", onBack = onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("后台播放", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (backgroundPlayback) {
                        "离开 App 或锁屏后继续播放，通知栏/锁屏可控制"
                    } else {
                        "离开播放页即暂停"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = backgroundPlayback,
                onCheckedChange = {
                    backgroundPlayback = it
                    store.backgroundPlayback = it
                },
            )
        }
        Spacer(Modifier.height(18.dp))
        InfoRow("通知栏 / 锁屏", "播放 · 上一集 / 下一集")
        InfoRow("画中画小窗", "播放页顶栏")
        InfoRow("小窗菜单", "上一集 / 暂停 · 播放 / 下一集")
        InfoRow("手势", "双击暂停 · 左右滑调进度 · 长按 3×")
        Spacer(Modifier.height(14.dp))
        Text(
            "倍速、字幕延迟、画面比例在播放页「更多」里调，不占设置页。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// 存储与模型
// ---------------------------------------------------------------------------

@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    projectCount: Int,
    favoriteCount: Int,
    onOpenModels: () -> Unit,
) {
    SettingsPage(title = "存储与模型", onBack = onBack) {
        InfoRow("模型管理", "进入", onOpenModels)
        InfoRow("字幕项目", projectCount.toString() + " 个")
        InfoRow("收藏", favoriteCount.toString() + " 个 · 不参与自动清理")
        InfoRow("历史记录", "上限 200 条（批次 3 可清空/导出）")
        InfoRow("设置 / 历史备份恢复", "批次 3 · B44")
        Spacer(Modifier.height(10.dp))
        Text(
            "删除项目只删字幕项目，不删视频；清理前都会二次确认。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}