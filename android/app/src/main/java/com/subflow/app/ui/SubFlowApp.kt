package com.subflow.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.subflow.app.data.GenerationHub
import com.subflow.app.data.GenerationStatus
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SavedSubtitleProject
import com.subflow.app.data.SubtitleProjectStore
import com.subflow.app.data.SubtitleRepository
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
    data object Settings : AppScreen
    data object Overlay : AppScreen
    data object Capture : AppScreen
    data object Models : AppScreen
    data object About : AppScreen
    data class Picker(val mode: PickMode) : AppScreen
    data class Result(val name: String, val cues: List<SubtitleCue>) : AppScreen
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
    var strongBackgroundAudio by remember {
        mutableStateOf(recognition.vadMode == VadMode.STRONG_BGM)
    }
    val translationSummary = run {
        val preset = translationSettings.preset()
        if (translationSettings.apiKey().isBlank() && preset.requiresKey) {
            "翻译：未配置（点右上角齿轮）"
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
    fun go(target: AppScreen, forward: Boolean = true) {
        navForward = forward
        screen = target
    }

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
        enabled = screen is AppScreen.Settings ||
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
            is AppScreen.Models -> go(AppScreen.Settings, forward = false)
            is AppScreen.About -> go(AppScreen.Settings, forward = false)
            is AppScreen.Generate -> {
                // Leaving the progress screen should not cancel the foreground job;
                // it keeps running and can be reopened from the notification.
                GenerationHub.onUserLeftRunningScreen()
                go(AppScreen.Home, forward = false)
            }
            else -> go(AppScreen.Home, forward = false)
        }
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            // Going deeper slides in from the right; coming back slides in from
            // the left. Without this, switching screens looked like an instant
            // jump rather than a navigation.
            val forward = navForward
            val enter = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 260)
            val exit = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 240)
            if (forward) {
                (slideInHorizontally(enter) { width -> width / 5 } +
                    fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(exit) { width -> -width / 10 } +
                        fadeOut(tween(180)))
            } else {
                (slideInHorizontally(enter) { width -> -width / 5 } +
                    fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(exit) { width -> width / 10 } +
                        fadeOut(tween(180)))
            }
        },
        label = "screen",
    ) { current ->
        when (current) {
        AppScreen.Home -> HomeScreen(
            scrollState = homeScrollState,
            onPickVideo = { go(AppScreen.Picker(PickMode.PLAY)) },
            onGenerate = { go(AppScreen.Picker(PickMode.GENERATE)) },
            onOpenSettings = { go(AppScreen.Settings) },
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
        AppScreen.Settings -> SettingsScreen(
            onBack = { go(AppScreen.Home, forward = false) },
            onOpenOverlay = {
                overlayBackTo = AppScreen.Settings
                go(AppScreen.Overlay)
            },
            onOpenModels = { go(AppScreen.Models) },
            onOpenAbout = { go(AppScreen.About) },
        )
        AppScreen.Overlay -> OverlayScreen(onBack = { go(overlayBackTo, forward = false) })
        AppScreen.Models -> ModelManagementScreen(
            onBack = { go(AppScreen.Settings, forward = false) },
        )
        AppScreen.About -> AboutScreen(
            onBack = { go(AppScreen.Settings, forward = false) },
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
                if (current.mode == PickMode.PLAY) {
                    playerBackTo = AppScreen.Home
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
        is AppScreen.Player -> PlayerScreen(
            videoUri = current.uri,
            videoName = current.name,
            initialCues = current.cues,
            initialSubtitleName = current.subtitleName,
            onBack = {
                recentProjects = SubtitleProjectStore.list(context)
                go(playerBackTo, forward = false)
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
        }
    }
}