package com.subflow.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.LocalMedia
import com.subflow.app.data.MediaLibrary
import com.subflow.app.data.PlayerStateStore
import com.subflow.app.data.library.LibraryData
import com.subflow.app.data.library.LibraryStore
import com.subflow.app.ui.files.FileBrowserScreen
import com.subflow.app.ui.files.SafManagerScreen
import com.subflow.app.ui.library.LibraryScreen
import com.subflow.app.ui.nav.AppTab
import com.subflow.app.ui.nav.SubFlowBottomBar
import com.subflow.app.ui.settings.AppearanceSettingsScreen
import com.subflow.app.ui.settings.PlaybackSettingsScreen
import com.subflow.app.ui.settings.SettingsHomeScreen
import com.subflow.app.ui.settings.LanguageSettingsScreen
import com.subflow.app.ui.settings.StorageSettingsScreen
import com.subflow.app.ui.settings.SubtitleSettingsScreen
import com.subflow.app.ui.settings.TranslateSettingsScreen
import com.subflow.app.ui.tasks.TasksScreen
import com.subflow.app.ui.theme.AppearanceSettings
import com.subflow.app.ui.theme.ThemeMode
import com.subflow.app.ui.theme.ThemeHub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.SubtitleRepository
import com.subflow.app.data.TranslationSettings
import com.subflow.app.data.VadMode

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

private enum class PickMode { PLAY, GENERATE }

private sealed interface AppScreen {
    data object Home : AppScreen
    data class Player(
        val uri: Uri,
        val name: String,
        val cues: List<SubtitleCue> = emptyList(),
        val subtitleName: String = "",
    ) : AppScreen
    data class Generate(val uri: Uri, val name: String, val audioOnly: Boolean) : AppScreen
    data object SettingsHome : AppScreen
    data object Appearance : AppScreen
    data object Translate : AppScreen
    data object Language : AppScreen
    data object SubtitleSettings : AppScreen
    data object Playback : AppScreen
    data object Storage : AppScreen
    data object SafManager : AppScreen
    data object Library : AppScreen
    data object Tasks : AppScreen
    data object FileBrowser : AppScreen
    data object Overlay : AppScreen
    data object Capture : AppScreen
    data object Models : AppScreen
    data object About : AppScreen
    data class Picker(val mode: PickMode) : AppScreen
    data class Result(val name: String, val cues: List<SubtitleCue>) : AppScreen
    data class MultiPicker(val playlistId: String?) : AppScreen
}

@Composable
fun SubFlowApp() {
    val context = LocalContext.current
    val activity = context.findActivity()
    val initialUri = activity?.intent?.data
    val initialName = initialUri?.let {
        SubtitleRepository.displayName(context, it) ?: "本地视频"
    } ?: ""

    val recognition = remember { com.subflow.app.data.RecognitionSettings(context) }
    val translationSettings = remember { com.subflow.app.data.TranslationSettings(context) }
    var language by remember { mutableStateOf(recognition.language) }
    var librarySection by remember { mutableStateOf("projects") }
    var strongBackgroundAudio by remember {
        mutableStateOf(recognition.vadMode == VadMode.STRONG_BGM)
    }
    val translationSummary = run {
        val preset = translationSettings.preset()
        if (translationSettings.engine == TranslationSettings.ENGINE_OFFLINE) {
            "翻译：离线（本机）"
        } else if (translationSettings.apiKey().isBlank() && preset.requiresKey) {
            "翻译：未配置（设置 → 翻译）"
        } else {
            "翻译：" + preset.displayName + " · " + translationSettings.effectiveModel()
        }
    }

    var screen by remember {
        mutableStateOf<AppScreen>(
            if (initialUri != null) AppScreen.Player(initialUri, initialName) else AppScreen.Home,
        )
    }
    // Overlay setup is reachable from both Home and Settings; Back returns to
    // whichever page the user came from instead of always dumping them Home.
    var overlayBackTo by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    // Keep Home's scroll position while the user visits a sub-page.
    val homeScrollState = rememberScrollState()
    // Back from a generated result returns to where generation started.
    var playerBackTo by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    var resultBackTo by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    var generationFromCapture by remember { mutableStateOf(false) }
    // Direction of the next transition. Deriving it from "target != Home" was
    // wrong for sibling pages (e.g. Settings -> Overlay -> Back to Settings
    // looked like going deeper). Every navigation states its direction.
    var navForward by remember { mutableStateOf(true) }
    // Where the picker was opened from, so play -> back returns there.
    var pickerBackTo by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    var browserForGenerate by remember { mutableStateOf(false) }
    var browserForPlay by remember { mutableStateOf(false) }
    fun go(target: AppScreen, forward: Boolean = true) {
        navForward = forward
        screen = target
    }

    // Batch 1 library seam: history/favorites/playlists live here, UI comes later.
    val libraryStore = remember { LibraryStore(context) }
    var libraryData by remember { mutableStateOf<LibraryData>(libraryStore.load()) }
    var mediaNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(libraryData.playlists, libraryData.favorites) {
        mediaNames = withContext(Dispatchers.IO) {
            runCatching {
                MediaLibrary.query(context).associate { it.uri.toString() to it.name }
            }.getOrDefault(emptyMap())
        }
    }

    // Every way into the player (home project card, library, file browser,
    // notification intent) must land in the watch history. Recording at the
    // call sites was easy to miss, so the screen itself is the source of truth.
    LaunchedEffect(screen) {
        val player = screen as? AppScreen.Player ?: return@LaunchedEffect
        libraryData = libraryStore.recordOpen(player.uri.toString(), player.name)
    }
    val appearanceSettings = remember { AppearanceSettings(context) }
    val themeMode by ThemeHub.mode.collectAsState()
    var generateTranslate by remember { mutableStateOf(translationSettings.generateTranslate) }

    // Double-back to leave the app: the first system back on Home shows a hint,
    // the second one within 2 seconds finishes the activity. Without this a
    // single edge-swipe on Home dropped the user straight to the launcher.
    var lastHomeBackAt by remember { mutableStateOf(0L) }
    BackHandler(enabled = screen is AppScreen.Home) {
        val now = System.currentTimeMillis()
        val armed = now - lastHomeBackAt <= 2_000L
        if (armed) {
            activity?.finish()
        } else {
            lastHomeBackAt = now
            Toast.makeText(context, "再返回一次退出", Toast.LENGTH_SHORT).show()
        }
    }

    // ACTION_GET_CONTENT instead of OPEN_DOCUMENT: some vendor "Files" apps
    // (e.g. version 45.0.0.8 on the tester's device) crash on OPEN_DOCUMENT.
    val playPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = SubtitleRepository.displayName(context, uri) ?: "本地视频"
            libraryData = libraryStore.recordOpen(uri.toString(), name)
            playerBackTo = pickerBackTo
            go(AppScreen.Player(uri, name))
        }
    }

    val generatePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val name = SubtitleRepository.displayName(context, uri) ?: "本地视频"
            libraryData = libraryStore.recordOpen(uri.toString(), name)
            val mime = context.contentResolver.getType(uri).orEmpty()
            val audioOnly = mime.startsWith("audio/") ||
                name.substringAfterLast('.', "").lowercase() in setOf("wav", "mp3", "m4a", "aac", "flac", "ogg")
            // Start the foreground service here, while the activity is still in
            // the foreground: Android rejects FGS starts from the background,
            // and locking the screen right after the picker used to lose the job.
            val spec = com.subflow.app.data.ModelSelection.resolveFor(context, recognition.language)
            if (com.subflow.app.data.ModelManager.isInstalled(context, spec)) {
                runCatching {
                    com.subflow.app.service.GenerationService.start(context, uri, name, audioOnly)
                }
            }
            go(AppScreen.Generate(uri, name, audioOnly))
        }
    }

    // If the generation finishes while the UI is gone (screen off, app sent to
    // background, activity recreated), open the result when the user is back in
    // the app instead of leaving them on the home screen with the notification
    // already dismissed.
    var resumed by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true
            if (event == Lifecycle.Event.ON_PAUSE) resumed = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pendingCheckpoint by remember { mutableStateOf<com.subflow.app.data.GenerationCheckpoint?>(null) }
    var recentProjects by remember { mutableStateOf<List<SavedSubtitleProject>>(emptyList()) }
    val generationStatus by GenerationHub.status.collectAsState()
    val autoOpenRunning by GenerationHub.autoOpenRunning.collectAsState()
    // Where "model management" and "about" should return to.
    var settingsBackTo by remember { mutableStateOf<AppScreen>(AppScreen.SettingsHome) }
    var browserBackTo by remember { mutableStateOf<AppScreen>(AppScreen.Home) }
    LaunchedEffect(resumed, generationStatus) {
        if (resumed) {
            pendingCheckpoint = com.subflow.app.data.GenerationStore.list(context).firstOrNull()
            recentProjects = SubtitleProjectStore.list(context)
                .filter { it.kind != SavedSubtitleProject.KIND_CAPTURE }
            // Tapping the recording notification should land on the capture screen.
            if (com.subflow.app.data.CaptureHub.openRequested) {
                com.subflow.app.data.CaptureHub.openRequested = false
                go(AppScreen.Capture)
            }
        }
    }
    LaunchedEffect(generationStatus, resumed, autoOpenRunning) {
        if (!resumed) return@LaunchedEffect
        if (screen !is AppScreen.Home) return@LaunchedEffect
        val uri = GenerationHub.lastVideoUri ?: return@LaunchedEffect
        if (generationStatus is GenerationStatus.Done && GenerationHub.resultConsumed) {
            return@LaunchedEffect
        }
        when (val current = generationStatus) {
            // Tapping the notification while the service is still running must
            // land on the progress screen, not on the home screen.
            is GenerationStatus.Running -> {
                // Back from the progress screen keeps the job alive but must not
                // immediately drag the user back into it.
                if (autoOpenRunning) {
                    go(
                        AppScreen.Generate(
                            uri, GenerationHub.lastVideoName, GenerationHub.lastAudioOnly,
                        ),
                    )
                }
            }
            is GenerationStatus.Done -> {
                // The Done may be from video A while B is already starting;
                // use the URI carried by the result, not lastVideoUri.
                val doneUri = current.videoUri?.let(Uri::parse) ?: uri
                GenerationHub.resultConsumed = true
                playerBackTo = if (generationFromCapture) AppScreen.Capture else AppScreen.Home
                resultBackTo = playerBackTo
                generationFromCapture = false
                go(
                    if (GenerationHub.lastAudioOnly) {
                        AppScreen.Result(GenerationHub.lastVideoName, current.cues)
                    } else {
                        AppScreen.Player(
                            uri = doneUri,
                            name = GenerationHub.lastVideoName,
                            cues = current.cues,
                            subtitleName = "AI 字幕",
                        )
                    },
                )
            }
            else -> Unit
        }
    }

    // System back / edge-swipe must go up one level, not leave the app.
    // PlayerScreen installs its own handler (pause + back), so it is excluded.
    BackHandler(
        enabled = screen is AppScreen.Library ||
            screen is AppScreen.Tasks ||
            screen is AppScreen.SettingsHome ||
            screen is AppScreen.Appearance ||
            screen is AppScreen.Translate ||
            screen is AppScreen.Language ||
            screen is AppScreen.SubtitleSettings ||
            screen is AppScreen.Playback ||
            screen is AppScreen.Storage ||
            screen is AppScreen.SafManager ||
            screen is AppScreen.Overlay ||
            screen is AppScreen.Capture ||
            screen is AppScreen.Models ||
            screen is AppScreen.About ||
            screen is AppScreen.Generate ||
            screen is AppScreen.Result ||
            screen is AppScreen.Picker,
    ) {
        when (screen) {
            is AppScreen.Overlay -> go(overlayBackTo, forward = false)
            is AppScreen.Models -> go(settingsBackTo, forward = false)
            is AppScreen.About -> go(settingsBackTo, forward = false)
            is AppScreen.Appearance,
            is AppScreen.Translate,
            is AppScreen.Language,
            is AppScreen.SubtitleSettings,
            is AppScreen.Playback,
            is AppScreen.Storage,
            -> go(AppScreen.SettingsHome, forward = false)
            is AppScreen.SafManager -> go(AppScreen.Storage, forward = false)
            is AppScreen.Generate -> {
                // Leaving the progress screen should not cancel the foreground job;
                // it keeps running and can be reopened from the notification.
                GenerationHub.onUserLeftRunningScreen()
                go(AppScreen.Home, forward = false)
            }
            // Tab roots (and everything else) step back to Home first.
            else -> go(AppScreen.Home, forward = false)
        }
    }

    val currentTab = when (screen) {
        is AppScreen.Home -> AppTab.HOME
        is AppScreen.Library -> AppTab.LIBRARY
        is AppScreen.Tasks -> AppTab.TASKS
        is AppScreen.SettingsHome -> AppTab.SETTINGS
        else -> null
    }
    // Sub-pages highlight the tab they belong to, so the bar never jumps around.
    val barTab = currentTab ?: when (screen) {
        is AppScreen.FileBrowser ->
            if (browserBackTo is AppScreen.Library) AppTab.LIBRARY else AppTab.HOME
        is AppScreen.Picker, is AppScreen.Result, is AppScreen.Overlay -> AppTab.HOME
        is AppScreen.MultiPicker -> AppTab.LIBRARY
        else -> AppTab.SETTINGS
    }

    // Keep the bar on content screens so the layout height does not change
    // while navigating (that change was what read as an upward "jump").
    val showTabBar = screen is AppScreen.Home ||
        screen is AppScreen.Library ||
        screen is AppScreen.Tasks ||
        screen is AppScreen.SettingsHome ||
        screen is AppScreen.Appearance ||
        screen is AppScreen.Translate ||
        screen is AppScreen.Language ||
        screen is AppScreen.SubtitleSettings ||
        screen is AppScreen.Playback ||
        screen is AppScreen.Storage ||
        screen is AppScreen.FileBrowser ||
        screen is AppScreen.Picker ||
        screen is AppScreen.About ||
        screen is AppScreen.Models ||
        screen is AppScreen.Result ||
        screen is AppScreen.Overlay ||
        screen is AppScreen.MultiPicker

    // The player renders above the shell so entering it never resizes the
    // shell (that resize was the "jump"). Keep the last content screen behind.
    var lastShellScreen by remember { mutableStateOf<AppScreen>(screen) }
    LaunchedEffect(screen) {
        if (screen !is AppScreen.Player) lastShellScreen = screen
    }
    val shellTarget = if (screen is AppScreen.Player) lastShellScreen else screen

    fun contentPage(target: AppScreen): Boolean = when (target) {
        is AppScreen.Home,
        is AppScreen.Library,
        is AppScreen.Tasks,
        is AppScreen.SettingsHome,
        is AppScreen.Appearance,
        is AppScreen.Translate,
        is AppScreen.Language,
        is AppScreen.SubtitleSettings,
        is AppScreen.Playback,
        is AppScreen.Storage,
        is AppScreen.FileBrowser,
        is AppScreen.Picker,
        is AppScreen.About,
        is AppScreen.Models,
        is AppScreen.Result,
        is AppScreen.Overlay,
        is AppScreen.MultiPicker,
        -> true
        else -> false
    }

    fun tabFor(target: AppScreen): AppTab? = when (target) {
        is AppScreen.Home -> AppTab.HOME
        is AppScreen.Library -> AppTab.LIBRARY
        is AppScreen.Tasks -> AppTab.TASKS
        is AppScreen.SettingsHome -> AppTab.SETTINGS
        else -> null
    }

    fun selectTab(tab: AppTab, forward: Boolean) {
        val target = when (tab) {
            AppTab.HOME -> AppScreen.Home
            AppTab.LIBRARY -> AppScreen.Library
            AppTab.TASKS -> AppScreen.Tasks
            AppTab.SETTINGS -> AppScreen.SettingsHome
        }
        go(target, forward = forward)
    }

    val swipeModifier = if (showTabBar && currentTab != null) {
        Modifier.pointerInput(currentTab, screen) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = {
                    val order = AppTab.entries
                    val index = order.indexOf(currentTab)
                    if (total < -150f && index < order.lastIndex) {
                        selectTab(order[index + 1], forward = true)
                    } else if (total > 150f && index > 0) {
                        selectTab(order[index - 1], forward = false)
                    }
                    total = 0f
                },
                onHorizontalDrag = { change, dragAmount ->
                    total += dragAmount
                    if (kotlin.math.abs(total) > 40f) change.consume()
                },
            )
        }
    } else {
        Modifier
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).then(swipeModifier)) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
    AnimatedContent(
        targetState = shellTarget,
        transitionSpec = {
            // Tab roots are peers: switching between them must read as a
            // horizontal page turn, and the direction must follow the tab
            // order (Home -> Library goes left; Library -> Home goes right).
            // Deeper pages keep the crossfade so the bar/size never jumps.
            val fromTab = tabFor(initialState)
            val toTab = tabFor(targetState)
            val forward = navForward
            when {
                fromTab != null && toTab != null && fromTab != toTab -> {
                    (slideInHorizontally(tween(260)) { width ->
                        if (forward) width else -width
                    } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(260)) { width ->
                            if (forward) -width else width
                        } + fadeOut(tween(140)))
                }
                // Deep pages use a short crossfade. Sliding whole screens was
                // visibly janky on the phone, and the bar height never changes.
                contentPage(initialState) && contentPage(targetState) -> {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(160))
                }
                else -> fadeIn(tween(180)) togetherWith fadeOut(tween(140))
            }
        },
        label = "screen",
    ) { current ->
        when (current) {
        AppScreen.Home -> HomeScreen(
            scrollState = homeScrollState,
            onPickVideo = {
                browserForGenerate = false
                browserForPlay = true
                browserBackTo = AppScreen.Home
                go(AppScreen.FileBrowser)
            },
            onGenerate = {
                browserForGenerate = true
                browserForPlay = false
                browserBackTo = AppScreen.Home
                go(AppScreen.FileBrowser)
            },
            onOpenSettings = { go(AppScreen.SettingsHome) },
            onOpenLibrary = { go(AppScreen.Library) },
            onOpenFiles = {
                browserBackTo = AppScreen.Home
                go(AppScreen.FileBrowser)
            },
            onOpenOverlay = {
                overlayBackTo = AppScreen.Home
                go(AppScreen.Overlay)
            },
            onCaptureAudio = { go(AppScreen.Capture) },
            language = language,
            onLanguageChange = { picked ->
                language = picked
                recognition.language = picked
            },
            strongBackgroundAudio = strongBackgroundAudio,
            onStrongBackgroundChange = { enabled ->
                strongBackgroundAudio = enabled
                recognition.vadMode = if (enabled) VadMode.STRONG_BGM else VadMode.ENERGY
            },
            generateTranslate = generateTranslate,
            onGenerateTranslateChange = { enabled ->
                generateTranslate = enabled
                translationSettings.generateTranslate = enabled
            },
            translationSummary = translationSummary,
            pendingName = pendingCheckpoint?.videoName,
            pendingDone = pendingCheckpoint?.doneChunks ?: 0,
            runningStage = (generationStatus as? GenerationStatus.Running)?.stage,
            runningProgress = (generationStatus as? GenerationStatus.Running)?.progress ?: 0f,
            onOpenRunning = {
                val runningUri = GenerationHub.lastVideoUri
                if (runningUri != null) {
                    GenerationHub.onUserRequestedRunningScreen()
                    go(
                        AppScreen.Generate(
                            runningUri, GenerationHub.lastVideoName, GenerationHub.lastAudioOnly,
                        ),
                    )
                }
            },
            onCancelRunning = {
                com.subflow.app.service.GenerationService.cancel(context)
            },
            recentProjects = recentProjects,
            onOpenProject = { project ->
                playerBackTo = AppScreen.Home
                val projectUri = Uri.parse(project.uri)
                go(
                    AppScreen.Player(
                        uri = projectUri,
                        name = project.name,
                        cues = project.cues,
                        subtitleName = "已保存字幕",
                    ),
                )
            },
            continueWatching = libraryData.history.filter { it.positionMs > 5_000L }.take(6),
            onOpenHistoryVideo = { video ->
                playerBackTo = AppScreen.Home
                go(AppScreen.Player(Uri.parse(video.uri), video.name))
            },
            onResumePending = {
                val checkpoint = pendingCheckpoint ?: return@HomeScreen
                val savedLanguage = runCatching {
                    com.subflow.app.data.AsrLanguage.valueOf(checkpoint.language)
                }.getOrDefault(com.subflow.app.data.AsrLanguage.AUTO)
                recognition.language = savedLanguage
                language = savedLanguage
                val savedMode = runCatching {
                    VadMode.valueOf(checkpoint.vadMode)
                }.getOrDefault(VadMode.ENERGY)
                recognition.vadMode = savedMode
                strongBackgroundAudio = savedMode == VadMode.STRONG_BGM
                generationFromCapture = false
                val resumeUri = Uri.parse(checkpoint.uri)
                runCatching {
                    com.subflow.app.service.GenerationService.start(
                        context, resumeUri, checkpoint.videoName, checkpoint.audioOnly,
                    )
                }
                pendingCheckpoint = null
                go(AppScreen.Generate(resumeUri, checkpoint.videoName, checkpoint.audioOnly))
            },
            onDiscardPending = {
                pendingCheckpoint?.let { checkpoint ->
                    runCatching {
                        com.subflow.app.data.GenerationStore.clear(
                            context,
                            checkpoint.uri,
                            com.subflow.app.data.AsrLanguage.valueOf(checkpoint.language),
                        )
                    }
                }
                pendingCheckpoint = null
            },
        )
        AppScreen.SettingsHome -> SettingsHomeScreen(
            appearanceSummary = themeMode.label,
            translationSummary = translationSummary.removePrefix("翻译："),
            languageSummary = "语言 " + languageName(language) +
                (if (strongBackgroundAudio) " · 强背景音" else ""),
            subtitleSummary = "悬浮字幕 / 对时 · 样式在播放页",
            playbackSummary = "后台播放 " +
                (if (PlayerStateStore(context).backgroundPlayback) "开" else "关") +
                " · 通知栏/锁屏 · 画中画",
            storageSummary = recentProjects.size.toString() + " 个项目 · 收藏 " +
                libraryData.favorites.size,
            onOpenAppearance = { go(AppScreen.Appearance) },
            onOpenTranslate = { go(AppScreen.Translate) },
            onOpenLanguage = { go(AppScreen.Language) },
            onOpenSubtitle = { go(AppScreen.SubtitleSettings) },
            onOpenPlayback = { go(AppScreen.Playback) },
            onOpenStorage = { go(AppScreen.Storage) },
            onOpenAbout = {
                settingsBackTo = AppScreen.SettingsHome
                go(AppScreen.About)
            },
        )
        AppScreen.Appearance -> AppearanceSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
            mode = themeMode,
            onModeChange = { appearanceSettings.mode = it },
        )
        AppScreen.Translate -> TranslateSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
        )
        AppScreen.Language -> LanguageSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
            language = language,
            onLanguageChange = { picked ->
                language = picked
                recognition.language = picked
            },
            strongBackgroundAudio = strongBackgroundAudio,
            onStrongBackgroundChange = { enabled ->
                strongBackgroundAudio = enabled
                recognition.vadMode = if (enabled) VadMode.STRONG_BGM else VadMode.ENERGY
            },
            onOpenModels = {
                settingsBackTo = AppScreen.Language
                go(AppScreen.Models)
            },
        )
        AppScreen.SubtitleSettings -> SubtitleSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
            onOpenOverlay = {
                overlayBackTo = AppScreen.SubtitleSettings
                go(AppScreen.Overlay)
            },
        )
        AppScreen.Playback -> PlaybackSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
        )
        AppScreen.Storage -> StorageSettingsScreen(
            onBack = { go(AppScreen.SettingsHome, forward = false) },
            projectCount = recentProjects.size,
            favoriteCount = libraryData.favorites.size,
            onOpenModels = {
                settingsBackTo = AppScreen.Storage
                go(AppScreen.Models)
            },
            onOpenSafManager = { go(AppScreen.SafManager) },
            onOpenProjects = {
                librarySection = "projects"
                go(AppScreen.Library)
            },
            onOpenFavorites = {
                librarySection = "favorites"
                go(AppScreen.Library)
            },
            onOpenHistory = {
                librarySection = "history"
                go(AppScreen.Library)
            },
        )
        AppScreen.SafManager -> SafManagerScreen(
            onBack = { go(AppScreen.Storage, forward = false) },
        )
        AppScreen.Library -> LibraryScreen(
            initialSection = librarySection,
            projects = recentProjects,
            library = libraryData,
            mediaName = { uri -> mediaNames[uri].orEmpty() },
            onBrowseFiles = {
                browserBackTo = AppScreen.Library
                go(AppScreen.FileBrowser)
            },
            onOpenProject = { project ->
                playerBackTo = AppScreen.Library
                go(
                    AppScreen.Player(
                        uri = Uri.parse(project.uri),
                        name = project.name,
                        cues = project.cues,
                        subtitleName = "已保存字幕",
                    ),
                )
            },
            onDeleteProject = { project ->
                SubtitleProjectStore.delete(context, project.uri)
                recentProjects = SubtitleProjectStore.list(context)
            },
            onOpenVideo = { video ->
                playerBackTo = AppScreen.Library
                go(AppScreen.Player(Uri.parse(video.uri), video.name))
            },
            onCreatePlaylist = { name ->
                val updated = libraryStore.createPlaylist(name)
                libraryData = updated
                updated.playlists.lastOrNull()?.id?.let { id ->
                    go(AppScreen.MultiPicker(id))
                }
            },
            onPlayUri = { uri, name ->
                playerBackTo = AppScreen.Library
                go(AppScreen.Player(Uri.parse(uri), name))
            },
            onRemoveFromPlaylist = { playlistId, uri ->
                libraryData = libraryStore.removeFromPlaylist(playlistId, uri)
            },
            onMovePlaylistItem = { playlistId, from, to ->
                libraryData = libraryStore.movePlaylistItem(playlistId, from, to)
            },
            onAddToPlaylistFiles = { playlistId ->
                go(AppScreen.MultiPicker(playlistId))
            },
            onAddFavoriteFiles = {
                go(AppScreen.MultiPicker(null))
            },
            onRenamePlaylist = { playlistId, name ->
                libraryData = libraryStore.renamePlaylist(playlistId, name)
            },
            onDeletePlaylist = { playlistId ->
                libraryData = libraryStore.deletePlaylist(playlistId)
            },
            onRemoveFavorite = { uri, name ->
                libraryData = libraryStore.toggleFavorite(uri, name)
            },
            onClearHistory = {
                libraryData = libraryStore.clearHistory()
            },
        )
        is AppScreen.MultiPicker -> FileBrowserScreen(
            onBack = { go(AppScreen.Library, forward = false) },
            pickForCollection = true,
            favorites = libraryData.favorites.map { it.uri }.toSet(),
            playlistNames = libraryData.playlists,
            recentOpened = libraryData.history,
            onToggleFavorite = { media ->
                libraryData = libraryStore.toggleFavorite(
                    media.uri.toString(),
                    media.name,
                )
            },
            onPlay = {},
            onGenerate = {},
            onAddToPlaylist = { playlistId, media ->
                libraryData = libraryStore.addToPlaylist(playlistId, media.uri.toString())
            },
            onCreatePlaylist = { name, media ->
                val updated = libraryStore.createPlaylist(name)
                val id = updated.playlists.lastOrNull()?.id
                libraryData = if (id != null) {
                    libraryStore.addToPlaylist(id, media.uri.toString())
                } else {
                    updated
                }
            },
            onPickMany = { chosen ->
                var data = libraryData
                val playlistId = current.playlistId
                if (playlistId != null) {
                    chosen.forEach { media ->
                        data = libraryStore.addToPlaylist(playlistId, media.uri.toString())
                    }
                } else {
                    chosen.forEach { media ->
                        val uri = media.uri.toString()
                        if (data.favorites.none { it.uri == uri }) {
                            data = libraryStore.toggleFavorite(uri, media.name)
                        }
                    }
                }
                libraryData = data
                go(AppScreen.Library, forward = false)
            },
        )
        AppScreen.FileBrowser -> FileBrowserScreen(
            onBack = {
                browserForGenerate = false
                browserForPlay = false
                go(browserBackTo, forward = false)
            },
            pickForGenerate = browserForGenerate,
            pickForPlay = browserForPlay,
            favorites = libraryData.favorites.map { it.uri }.toSet(),
            playlistNames = libraryData.playlists,
            recentOpened = libraryData.history,
            onToggleFavorite = { media ->
                libraryData = libraryStore.toggleFavorite(media.uri.toString(), media.name)
            },
            onPlay = { media ->
                libraryData = libraryStore.recordOpen(media.uri.toString(), media.name)
                browserForGenerate = false
                browserForPlay = false
                playerBackTo = AppScreen.FileBrowser
                go(AppScreen.Player(media.uri, media.name))
            },
            onGenerate = { media ->
                libraryData = libraryStore.recordOpen(media.uri.toString(), media.name)
                browserForGenerate = false
                browserForPlay = false
                generationFromCapture = false
                val spec = com.subflow.app.data.ModelSelection.resolveFor(
                    context,
                    recognition.language,
                )
                if (com.subflow.app.data.ModelManager.isInstalled(context, spec)) {
                    runCatching {
                        com.subflow.app.service.GenerationService.start(
                            context, media.uri, media.name, media.audioOnly,
                        )
                    }
                }
                go(AppScreen.Generate(media.uri, media.name, media.audioOnly))
            },
            onAddToPlaylist = { playlistId, media ->
                libraryData = libraryStore.addToPlaylist(playlistId, media.uri.toString())
            },
            onCreatePlaylist = { name, media ->
                val created = libraryStore.createPlaylist(name)
                val playlistId = created.playlists.last().id
                libraryData = libraryStore.addToPlaylist(playlistId, media.uri.toString())
            },
        )
        AppScreen.Tasks -> TasksScreen(
            runningStage = (generationStatus as? GenerationStatus.Running)?.stage,
            runningProgress = (generationStatus as? GenerationStatus.Running)?.progress ?: 0f,
            onOpenRunning = {
                val runningUri = GenerationHub.lastVideoUri
                if (runningUri != null) {
                    GenerationHub.onUserRequestedRunningScreen()
                    go(
                        AppScreen.Generate(
                            runningUri, GenerationHub.lastVideoName, GenerationHub.lastAudioOnly,
                        ),
                    )
                }
            },
            onCancelRunning = {
                com.subflow.app.service.GenerationService.cancel(context)
            },
            pendingName = pendingCheckpoint?.videoName,
            pendingDone = pendingCheckpoint?.doneChunks ?: 0,
            onResumePending = {
                val checkpoint = pendingCheckpoint ?: return@TasksScreen
                val savedLanguage = runCatching {
                    com.subflow.app.data.AsrLanguage.valueOf(checkpoint.language)
                }.getOrDefault(com.subflow.app.data.AsrLanguage.AUTO)
                recognition.language = savedLanguage
                language = savedLanguage
                val savedMode = runCatching {
                    VadMode.valueOf(checkpoint.vadMode)
                }.getOrDefault(VadMode.ENERGY)
                recognition.vadMode = savedMode
                strongBackgroundAudio = savedMode == VadMode.STRONG_BGM
                generationFromCapture = false
                val resumeUri = Uri.parse(checkpoint.uri)
                runCatching {
                    com.subflow.app.service.GenerationService.start(
                        context, resumeUri, checkpoint.videoName, checkpoint.audioOnly,
                    )
                }
                pendingCheckpoint = null
                go(AppScreen.Generate(resumeUri, checkpoint.videoName, checkpoint.audioOnly))
            },
            onDiscardPending = {
                pendingCheckpoint?.let { checkpoint ->
                    runCatching {
                        com.subflow.app.data.GenerationStore.clear(
                            context,
                            checkpoint.uri,
                            com.subflow.app.data.AsrLanguage.valueOf(checkpoint.language),
                        )
                    }
                }
                pendingCheckpoint = null
            },
            projects = recentProjects,
            onOpenProject = { project ->
                playerBackTo = AppScreen.Tasks
                go(
                    AppScreen.Player(
                        uri = Uri.parse(project.uri),
                        name = project.name,
                        cues = project.cues,
                        subtitleName = "已保存字幕",
                    ),
                )
            },
            onDeleteProject = { project ->
                SubtitleProjectStore.delete(context, project.uri)
                recentProjects = SubtitleProjectStore.list(context)
            },
        )
        AppScreen.Overlay -> OverlayScreen(onBack = { go(overlayBackTo, forward = false) })
        AppScreen.Models -> ModelManagementScreen(
            onBack = { go(settingsBackTo, forward = false) },
        )
        AppScreen.About -> AboutScreen(
            onBack = { go(settingsBackTo, forward = false) },
        )
        AppScreen.Capture -> CaptureScreen(
            onBack = { go(AppScreen.Home, forward = false) },
            onStopRequested = {
                generationFromCapture = true
                go(AppScreen.Home, forward = false)
            },
        )
        is AppScreen.Picker -> MediaPickerScreen(
            title = if (current.mode == PickMode.PLAY) "选择视频" else "选择要生成字幕的视频",
            onBack = { go(AppScreen.Home, forward = false) },
            onPick = { media ->
                val name = media.name
                libraryData = libraryStore.recordOpen(media.uri.toString(), name)
                if (current.mode == PickMode.PLAY) {
                    playerBackTo = pickerBackTo
                    go(AppScreen.Player(media.uri, name))
                } else {
                    generationFromCapture = false
                    val spec = com.subflow.app.data.ModelSelection.resolveFor(context, recognition.language)
                    if (com.subflow.app.data.ModelManager.isInstalled(context, spec)) {
                        runCatching {
                            com.subflow.app.service.GenerationService.start(
                                context, media.uri, name, media.audioOnly,
                            )
                        }
                    }
                    go(AppScreen.Generate(media.uri, name, media.audioOnly))
                }
            },
            onSystemPicker = {
                go(AppScreen.Home, forward = false)
                if (current.mode == PickMode.PLAY) {
                    playPicker.launch("video/*")
                } else {
                    generatePicker.launch("*/*")
                }
            },
        )
        is AppScreen.Generate -> GenerateScreen(
            videoUri = current.uri,
            videoName = current.name,
            audioOnly = current.audioOnly,
            onBack = {
                GenerationHub.onUserLeftRunningScreen()
                go(AppScreen.Home, forward = false)
            },
            onReady = { cues ->
                GenerationHub.resultConsumed = true
                if (generationFromCapture) {
                    playerBackTo = AppScreen.Capture
                    resultBackTo = AppScreen.Capture
                } else {
                    playerBackTo = AppScreen.Home
                    resultBackTo = AppScreen.Home
                }
                generationFromCapture = false
                go(
                    if (current.audioOnly) {
                        AppScreen.Result(current.name, cues)
                    } else {
                        AppScreen.Player(
                            uri = current.uri,
                            name = current.name,
                            cues = cues,
                            subtitleName = "AI 字幕",
                        )
                    },
                )
            },
        )
        is AppScreen.Result -> ResultScreen(
            title = current.name,
            cues = current.cues,
            onBack = { go(resultBackTo, forward = false) },
            onOpenOverlay = {
                overlayBackTo = AppScreen.Home
                go(AppScreen.Overlay)
            },
        )
        else -> Unit
        }
        }
        }
        }
        if (showTabBar) {
            SubFlowBottomBar(
                current = barTab,
                onSelect = { tab ->
                    val from = currentTab ?: AppTab.HOME
                    selectTab(tab, forward = AppTab.entries.indexOf(tab) > AppTab.entries.indexOf(from))
                },
            )
        }
    }

    val playerState = screen as? AppScreen.Player
    var lastPlayerState by remember { mutableStateOf<AppScreen.Player?>(null) }
    LaunchedEffect(playerState) {
        if (playerState != null) lastPlayerState = playerState
    }
    // Fade the player in/out instead of removing it in one frame; the shell
    // underneath already shows the destination page.
    AnimatedVisibility(
        visible = playerState != null,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(180)),
    ) {
        val shown = playerState ?: lastPlayerState
        if (shown != null) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                PlayerScreen(
                    videoUri = shown.uri,
                    videoName = shown.name,
                    initialCues = shown.cues,
                    initialSubtitleName = shown.subtitleName,
                    favorites = libraryData.favorites.map { it.uri }.toSet(),
                    playlists = libraryData.playlists,
                    onToggleFavorite = { uri, name ->
                        libraryData = libraryStore.toggleFavorite(uri, name)
                    },
                    onAddToPlaylist = { playlistId, uri ->
                        libraryData = libraryStore.addToPlaylist(playlistId, uri)
                    },
                    onCreatePlaylistAndAdd = { name, uri ->
                        val updated = libraryStore.createPlaylist(name)
                        val id = updated.playlists.lastOrNull()?.id
                        libraryData = if (id != null) {
                            libraryStore.addToPlaylist(id, uri)
                        } else {
                            updated
                        }
                    },
                    onBack = {
                        recentProjects = SubtitleProjectStore.list(context)
                        go(playerBackTo, forward = false)
                    },
                )
            }
        }
    }
    }
}

private fun languageName(language: com.subflow.app.data.AsrLanguage): String = when (language) {
    com.subflow.app.data.AsrLanguage.AUTO -> "自动"
    com.subflow.app.data.AsrLanguage.ZH -> "中文"
    com.subflow.app.data.AsrLanguage.JA -> "日语"
    com.subflow.app.data.AsrLanguage.EN -> "英语"
    else -> "其他"
}
