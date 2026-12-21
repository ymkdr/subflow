@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.subflow.app.ui.settings

import com.subflow.app.data.AudioFxSettings
import com.subflow.app.data.BackupManager
import com.subflow.app.ui.components.SectionCard
import com.subflow.app.ui.components.SectionHeading
import com.subflow.app.ui.components.appCard
import com.subflow.app.ui.theme.SubFlowSpacing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import com.subflow.app.data.BackdropEntry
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.subflow.app.data.AsrLanguage
import com.subflow.app.data.ModelSelection
import com.subflow.app.data.PlayerStateStore
import com.subflow.app.data.RecognitionSettings
import com.subflow.app.data.TranslationClient
import com.subflow.app.data.OpusMt
import com.subflow.app.data.TranslationPresets
import com.subflow.app.data.TranslationRequest
import com.subflow.app.data.TranslationSettings
import com.subflow.app.data.VadMode
import com.subflow.app.data.CacheCleaner
import com.subflow.app.data.CaptureHub
import com.subflow.app.data.CaptureStatus
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStatus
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
        Spacer(Modifier.height(SubFlowSpacing.betweenGroups))
        Text(
            "设置",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(SubFlowSpacing.cardPadding))

        // Each row owns its padding so the entire width remains clickable.
        SectionCard(contentPadding = 0.dp) {
            Column {
                GroupRow(Icons.Filled.WbSunny, "外观", appearanceSummary, onOpenAppearance)
                GroupDivider()
                GroupRow(Icons.Filled.Translate, "翻译", translationSummary, onOpenTranslate)
                GroupDivider()
                GroupRow(Icons.Filled.Language, "识别与语言", languageSummary, onOpenLanguage)
                GroupDivider()
                GroupRow(Icons.Filled.Subtitles, "字幕与悬浮窗", subtitleSummary, onOpenSubtitle)
                GroupDivider()
                GroupRow(Icons.Filled.PlayArrow, "播放", playbackSummary, onOpenPlayback)
                GroupDivider()
                GroupRow(Icons.Filled.Storage, "存储与模型", storageSummary, onOpenStorage)
                GroupDivider()
                GroupRow(Icons.Filled.Info, "关于与诊断", "版本 · 隐私 · 开源许可", onOpenAbout)
            }
        }
        Spacer(Modifier.height(SubFlowSpacing.betweenGroups))
    }
}

private val GroupPadding = SubFlowSpacing.cardPadding
private val GroupIconSize = 24.dp
private val GroupIconGap = 12.dp

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = GroupPadding + GroupIconSize + GroupIconGap, end = GroupPadding),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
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
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = GroupPadding, vertical = SubFlowSpacing.withinGroup),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(GroupIconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f).padding(start = GroupIconGap, end = SubFlowSpacing.withinGroup)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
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
    scrollBottomInset: Boolean = false,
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
        // The shell already places the viewport above its navigation bar.
        val direction = LocalLayoutDirection.current
        val bottom = padding.calculateBottomPadding()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                    bottom = if (scrollBottomInset) 0.dp else bottom,
                )
                .verticalScroll(rememberScrollState())
                .padding(bottom = if (scrollBottomInset) bottom else 0.dp)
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
        var savedEntries by remember { mutableStateOf(store.entries()) }
        var pendingDelete by remember { mutableStateOf<BackdropEntry?>(null) }
        var addFailed by remember { mutableStateOf(false) }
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
            "支持静态图片和 GIF/动态 WebP。可以保存多张，点缩略图切换；图片会复制进 App，换掉相册原图也不影响。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                addFailed = false
                showPicker = true
            }) {
                Text("添加壁纸")
            }
            if (backdrop.active) {
                OutlinedButton(onClick = { store.clear() }) { Text("关闭背景") }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "我的壁纸" + if (savedEntries.isEmpty()) "" else " · " + savedEntries.size,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        if (savedEntries.isEmpty()) {
            Text(
                "还没有保存的壁纸。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                savedEntries.chunked(3).forEach { rowEntries ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowEntries.forEach { entry ->
                            WallpaperTile(
                                entry = entry,
                                active = backdrop.uri == entry.path,
                                onActivate = {
                                    store.activate(entry)
                                    savedEntries = store.entries()
                                },
                                onDelete = { pendingDelete = entry },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(3 - rowEntries.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (addFailed) {
            Spacer(Modifier.height(6.dp))
            Text(
                "没保存成功：最多 20 张，或这张图片读不出来。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (backdrop.active) {
            Spacer(Modifier.height(12.dp))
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
                        "只在本机读取相册，不经过系统文件管理器；选中的图片会加入「我的壁纸」，不会覆盖已有的。",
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
                                                val added = withContext(Dispatchers.IO) {
                                                    store.import(image.uri, image.name)
                                                }
                                                if (added != null) {
                                                    savedEntries = store.entries()
                                                    addFailed = false
                                                    showPicker = false
                                                } else {
                                                    addFailed = true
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

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这张壁纸？") },
            text = { Text("只删除 App 内保存的副本，不影响相册原图。") },
            confirmButton = {
                TextButton(onClick = {
                    store.remove(entry)
                    savedEntries = store.entries()
                    pendingDelete = null
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }
}
}

@Composable
private fun WallpaperTile(
    entry: BackdropEntry,
    active: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageLoader = rememberAppImageLoader()
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onActivate() }
            .then(
                if (active) {
                    Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(10.dp),
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        AsyncImage(
            model = entry.path,
            imageLoader = imageLoader,
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(48.dp)
                .background(Color.Black.copy(alpha = 0.28f), CircleShape),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "删除壁纸",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        if (active) {
            Text(
                "使用中",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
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
    var engine by remember { mutableStateOf(settings.engine) }
    var offlineBusy by remember { mutableStateOf(false) }
    var offlineTick by remember { mutableStateOf(0) }
    var offlineMessage by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    val preset = TranslationPresets.byId(presetId)

    fun persist() {
        settings.engine = engine
        settings.presetId = presetId
        settings.baseUrl = baseUrl
        settings.model = model
        settings.saveKeyOnDevice = saveKey
        settings.autoGlossary = autoGlossary
        settings.setApiKey(key)
    }

    SettingsPage(title = "翻译", onBack = onBack, scrollBottomInset = true) {
        SectionHeading("翻译引擎")
        Spacer(Modifier.height(SubFlowSpacing.withinGroup))
        SectionCard {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
                verticalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
            ) {
                TranslationChip(
                    selected = engine == TranslationSettings.ENGINE_OFFLINE,
                    onClick = { engine = TranslationSettings.ENGINE_OFFLINE },
                    label = { Text("离线（默认）") },
                )
                TranslationChip(
                    selected = engine == TranslationSettings.ENGINE_REMOTE,
                    onClick = { engine = TranslationSettings.ENGINE_REMOTE },
                    label = { Text("大模型") },
                )
            }
            Text(
                "大模型翻译会将字幕文本发送给服务商。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (engine != TranslationSettings.ENGINE_OFFLINE) {
                Text(
                    "请联网，选择服务商并填写 API Key。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(SubFlowSpacing.betweenGroups))
        SectionHeading("离线模型")
        Spacer(Modifier.height(SubFlowSpacing.withinGroup))
        SectionCard {
            Text(
                "首次从 hf-mirror 下载模型后，无需联网或 API Key。" +
                    "仅支持日语译中文（经英语，约 215 MB）和英语译中文（约 110 MB）。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val offlineReady = remember(offlineTick) { OpusMt.isReady(context, "ja") }
            OutlinedButton(
                enabled = !offlineBusy,
                border = if (offlineBusy) {
                    ButtonDefaults.outlinedButtonBorder(enabled = false)
                } else {
                    BorderStroke(1.dp, translationOutline())
                },
                onClick = {
                    offlineBusy = true
                    offlineMessage = null
                    scope.launch {
                        val pairs = OpusMt.pairsFor("ja") ?: emptyList()
                        val result = withContext(Dispatchers.IO) {
                            OpusMt.download(
                                context = context,
                                pairs = pairs,
                                onProgress = { progress ->
                                    offlineMessage = "下载中 " + (progress * 100).toInt() + "%"
                                },
                            )
                        }
                        offlineBusy = false
                        result.onFailure { error ->
                            offlineMessage = "下载失败：" + (error.message ?: "网络错误")
                            return@launch
                        }
                        val sample = withContext(Dispatchers.IO) {
                            runCatching {
                                OpusMt.translate(
                                    context = context,
                                    texts = listOf("こんにちは、今日はいい天気ですね。"),
                                    source = "ja",
                                )?.firstOrNull()
                            }.getOrNull()
                        }
                        offlineTick++
                        offlineMessage = when {
                            sample.isNullOrBlank() -> "模型已下载，但试译失败"
                            else -> "离线模型已就绪（日→中）：こんにちは… → " + sample
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    when {
                        offlineBusy -> "下载中…"
                        // Word joiners keep the language pair and its parentheses on one line.
                        offlineReady -> "检查 / 重新下载离线模型（\u2060日\u2060→\u2060中\u2060）"
                        else -> "下载离线模型（日→中，约 215 MB）"
                    },
                    textAlign = TextAlign.Center,
                )
            }
            offlineMessage?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(SubFlowSpacing.betweenGroups))
        SectionHeading("服务商")
        Spacer(Modifier.height(SubFlowSpacing.withinGroup))
        SectionCard {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
                verticalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
            ) {
                TranslationPresets.all.forEach { candidate ->
                    TranslationChip(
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                placeholder = { Text(preset.baseUrl.ifBlank { "https://…/v1" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("模型名") },
                placeholder = { Text(preset.defaultModel.ifBlank { "deepseek-flash" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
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
                Text("把 Key 保存在本机", style = MaterialTheme.typography.bodyMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = autoGlossary, onCheckedChange = { autoGlossary = it })
                Text("自动提取术语（多一次模型调用）", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "视频和音频不会上传。API Key 默认只保存在内存中。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(SubFlowSpacing.cardPadding))
        Button(
            onClick = {
                persist()
                messageIsError = false
                message = "已保存"
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) { Text("保存") }

        Spacer(Modifier.height(SubFlowSpacing.withinGroup))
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
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        ) {
            if (testing) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(SubFlowSpacing.withinGroup))
                    Text("正在测试…")
                }
            } else {
                Text("测试连接")
            }
        }

        val text = message
        if (text != null) {
            Spacer(Modifier.height(SubFlowSpacing.withinGroup))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (messageIsError) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun translationOutline(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)

@Composable
private fun TranslationChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = translationOutline(),
        ),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primaryContainer,
            selectedLabelColor = colors.onPrimaryContainer,
            selectedLeadingIconColor = colors.onPrimaryContainer,
        ),
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            }
        } else null,
    )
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
        // Live caption has its own streaming model; show whether it is on disk.
        val liveSpec = remember(language) {
            com.subflow.app.data.LiveModelSelection.specFor(language)
        }
        val liveContext = androidx.compose.ui.platform.LocalContext.current
        val liveInstalled = remember(liveSpec) {
            liveSpec != null && com.subflow.app.data.ModelManager.isInstalled(liveContext, liveSpec)
        }
        val liveName = liveSpec?.displayName.orEmpty()
        var showLiveInfo by remember { mutableStateOf(false) }
        InfoRow(
            "实时字幕模型",
            when {
                liveSpec == null -> "当前语言不需要"
                liveInstalled -> "已安装"
                else -> "未安装 · " + liveName
            },
            onClick = { showLiveInfo = true },
        )
        if (showLiveInfo) {
            AlertDialog(
                onDismissRequest = { showLiveInfo = false },
                title = { Text("实时字幕模型") },
                text = {
                    Text(
                        when {
                            liveSpec == null ->
                                "当前识别语言不需要实时字幕模型。"
                            liveInstalled ->
                                "已安装：" + liveName + "。\n\n" +
                                    "它用于「录制字幕」时的实时转写，和生成字幕用的离线模型是两套。"
                            else ->
                                "未安装：" + liveName + "。\n\n" +
                                    "它会在「录制字幕」首次使用时按需下载；也可以到模型管理里提前下载。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                confirmButton = {
                    if (!liveInstalled && liveSpec != null) {
                        TextButton(onClick = {
                            showLiveInfo = false
                            onOpenModels()
                        }) { Text("去模型管理") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLiveInfo = false }) { Text("知道了") }
                },
            )
        }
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
    val context = LocalContext.current
    val store = remember { PlayerStateStore(context) }
    var sidecarTree by remember { mutableStateOf(store.sidecarTreeUri) }
    val subtreePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            store.sidecarTreeUri = uri.toString()
            sidecarTree = uri.toString()
        }
    }
    SettingsPage(title = "字幕与悬浮窗", onBack = onBack) {
        InfoRow("外挂字幕文件夹", if (sidecarTree.isBlank()) "选择文件夹" else "已设置") {
            subtreePicker.launch(null)
        }
        if (sidecarTree.isNotBlank()) {
            InfoRow("清除外挂字幕文件夹", "清除") {
                store.sidecarTreeUri = ""
                sidecarTree = ""
            }
        }
        Text(
            "授权一个含 .srt/.ass/.vtt 的目录，播放同名视频时自动加载；只读，不会改动文件。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        InfoRow("悬浮字幕（其他 App 上层显示）", "进入", onOpenOverlay)
        Spacer(Modifier.height(10.dp))
        Text(
            "对时（±0.1 / ±0.5 秒、±1 分）在悬浮字幕页和通知栏里调，这里只是入口，不重复放控件。" +
                "字幕字号、颜色、透明度、位置和 ±10 秒偏移在播放页「更多 → 字幕样式与偏移」里调整，按视频记忆。",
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
    val audioFx = remember { AudioFxSettings(context) }
    val decoderSettings = remember { com.subflow.app.data.DecoderSettings(context) }
    var forceSoftwareDecoder by remember { mutableStateOf(decoderSettings.forceSoftware) }
    var preferredAudio by remember { mutableStateOf(audioFx.preferredAudioLanguage) }
    var boostDb by remember { mutableStateOf(audioFx.boostDb) }
    var audioDelay by remember { mutableStateOf(audioFx.delayMs) }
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
        Spacer(Modifier.height(10.dp))
        Spacer(Modifier.height(18.dp))
        Text("音频", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        InfoRow(
            "首选音轨",
            when (preferredAudio) {
                AudioFxSettings.LANG_ZH -> "中文"
                AudioFxSettings.LANG_JA -> "日语"
                AudioFxSettings.LANG_EN -> "英语"
                else -> "自动（第一条）"
            },
            onClick = {
                preferredAudio = when (preferredAudio) {
                    AudioFxSettings.LANG_AUTO -> AudioFxSettings.LANG_ZH
                    AudioFxSettings.LANG_ZH -> AudioFxSettings.LANG_JA
                    AudioFxSettings.LANG_JA -> AudioFxSettings.LANG_EN
                    else -> AudioFxSettings.LANG_AUTO
                }
                audioFx.preferredAudioLanguage = preferredAudio
                runCatching {
                    context.stopService(
                        android.content.Intent(
                            context,
                            com.subflow.app.service.PlaybackService::class.java,
                        ),
                    )
                }
            },
        )
        InfoRow(
            "音量增强",
            if (boostDb == 0) "关" else "+" + boostDb + " dB",
            onClick = {
                boostDb = when (boostDb) {
                    0 -> 6
                    6 -> 10
                    else -> 0
                }
                audioFx.boostDb = boostDb
                runCatching {
                    context.stopService(
                        android.content.Intent(
                            context,
                            com.subflow.app.service.PlaybackService::class.java,
                        ),
                    )
                }
            },
        )
        InfoRow(
            "音频延迟",
            (if (audioDelay > 0) "+" else "") + audioDelay + " ms",
            onClick = {
                audioDelay = if (audioDelay >= 300) -300 else audioDelay + 100
                audioFx.delayMs = audioDelay
                runCatching {
                    context.stopService(
                        android.content.Intent(
                            context,
                            com.subflow.app.service.PlaybackService::class.java,
                        ),
                    )
                }
            },
        )
        Text(
            "音轨语言、音量增强、音频延迟都在下次打开视频时生效（会重建播放服务）。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        InfoRow(
            "解码方式",
            if (forceSoftwareDecoder) "强制软解（兼容优先）" else "自动（硬件优先）",
            onClick = {
                forceSoftwareDecoder = !forceSoftwareDecoder
                decoderSettings.forceSoftware = forceSoftwareDecoder
                runCatching {
                    context.stopService(
                        android.content.Intent(
                            context,
                            com.subflow.app.service.PlaybackService::class.java,
                        ),
                    )
                }
            },
        )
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

@OptIn(coil.annotation.ExperimentalCoilApi::class)
@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    projectCount: Int,
    favoriteCount: Int,
    onOpenModels: () -> Unit,
    onOpenSafManager: () -> Unit = {},
    onOpenProjects: () -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    val cacheScope = rememberCoroutineScope()
    val imageLoader = rememberAppImageLoader()
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var clearingCache by remember { mutableStateOf(false) }
    val generationStatus by GenerationHub.status.collectAsState()
    val captureStatus by CaptureHub.status.collectAsState()
    val cacheBlocked = generationStatus is GenerationStatus.Running ||
        captureStatus is CaptureStatus.Recording ||
        captureStatus is CaptureStatus.Finishing
    LaunchedEffect(Unit) {
        cacheBytes = withContext(Dispatchers.IO) { CacheCleaner.cleanupBytes(context) }
    }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            val ok = BackupManager.export(context, uri)
            android.widget.Toast.makeText(
                context,
                if (ok) "备份已保存" else "备份失败，请换一个位置重试",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) restoreUri = uri }

    SettingsPage(title = "存储与模型", onBack = onBack) {
        InfoRow("模型管理", "进入", onOpenModels)
        InfoRow("文件夹管理（移动 / 重命名 / 新建）", "进入", onOpenSafManager)
        InfoRow("字幕项目", projectCount.toString() + " 个", onClick = onOpenProjects)
        InfoRow("收藏", favoriteCount.toString() + " 个 · 不参与自动清理", onClick = onOpenFavorites)
        InfoRow("历史记录", "上限 200 条", onClick = onOpenHistory)
        InfoRow(
            "清理缓存",
            when {
                clearingCache -> "清理中…"
                cacheBlocked -> "任务进行中"
                cacheBytes == null -> "计算中…"
                cacheBytes == 0L -> "0 B"
                else -> formatCacheSize(cacheBytes ?: 0L)
            },
            onClick = if (!cacheBlocked && !clearingCache && (cacheBytes ?: 0L) > 0L) {
                { showClearCacheDialog = true }
            } else {
                null
            },
        )
        InfoRow(
            "备份设置 / 历史",
            "导出 ZIP",
            onClick = { exportLauncher.launch("subflow-backup.zip") },
        )
        InfoRow(
            "恢复备份",
            "导入 ZIP",
            onClick = {
                importLauncher.launch(
                    arrayOf("application/zip", "application/octet-stream"),
                )
            },
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "备份含历史、播放列表、收藏、播放设置和字幕项目，不含视频与模型。恢复后会自动重启界面。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("恢复备份？") },
            text = { Text("会覆盖当前历史、列表、收藏和播放设置；视频文件不会动。") },
            confirmButton = {
                TextButton(onClick = {
                    val uri = restoreUri
                    restoreUri = null
                    if (uri != null) {
                        val ok = BackupManager.restore(context, uri)
                        android.widget.Toast.makeText(
                            context,
                            if (ok) "已恢复，界面将重启" else "恢复失败，文件可能不是有效备份",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        if (ok) (context as? android.app.Activity)?.recreate()
                    }
                }) { Text("恢复") }
            },
            dismissButton = {
                TextButton(onClick = { restoreUri = null }) { Text("取消") }
            },
        )
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = { Text("清理缓存？") },
            text = {
                Text(
                    "将清理约 " + formatCacheSize(cacheBytes ?: 0L) +
                        " 的临时缓存（帧缩略图、图片缩略图和分享字幕等）。\n\n" +
                        "字幕项目、历史、收藏、离线模型和壁纸不会删除；未完成的生成进度和录音会保留。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheDialog = false
                    cacheScope.launch {
                        clearingCache = true
                        val freed = withContext(Dispatchers.IO) {
                            runCatching { imageLoader.memoryCache?.clear() }
                            runCatching { imageLoader.diskCache?.clear() }
                            runCatching { CacheCleaner.clear(context) }.getOrNull()
                        }
                        cacheBytes = withContext(Dispatchers.IO) {
                            CacheCleaner.cleanupBytes(context)
                        }
                        clearingCache = false
                        android.widget.Toast.makeText(
                            context,
                            when {
                                freed == null -> "清理失败，请重试"
                                freed > 0L -> "已清理 " + formatCacheSize(freed)
                                else -> "缓存已是空的"
                            },
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("清理") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) { Text("取消") }
            },
        )
    }
}

private fun formatCacheSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L ->
        String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L ->
        String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    bytes > 0L -> "$bytes B"
    else -> "0 B"
}
