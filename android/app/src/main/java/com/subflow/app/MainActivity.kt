package com.subflow.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.subflow.app.data.BackdropHub
import com.subflow.app.data.BackdropSettings
import com.subflow.app.data.CaptureHub
import com.subflow.app.data.GenerationHub
import com.subflow.app.ui.AppBackdrop
import com.subflow.app.ui.SubFlowApp
import com.subflow.app.ui.theme.AppearanceSettings
import com.subflow.app.ui.theme.SubFlowTheme
import com.subflow.app.ui.theme.resolveDarkTheme
import com.subflow.app.ui.theme.ThemeHub
import com.subflow.app.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOpenGenerationIntent(intent)
        enableEdgeToEdge()
        ThemeHub.mode.value = AppearanceSettings(this).mode
        BackdropHub.state.value = BackdropSettings(this).state()
        setContent {
            val mode by ThemeHub.mode.collectAsState()
            val backdrop by BackdropHub.state.collectAsState()
            val dark = resolveDarkTheme(mode, backdrop, isSystemInDarkTheme())
            // Status/navigation icons must follow the app theme, not just the system one.
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SubFlowTheme(mode = mode, backdrop = backdrop) {
                AppBackdrop(backdrop, scrimDark = dark) {
                    SubFlowApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenGenerationIntent(intent)
    }

    /** Tapping the progress notification should reopen the progress screen. */
    private fun handleOpenGenerationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_GENERATION, false) == true) {
            GenerationHub.onUserRequestedRunningScreen()
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_CAPTURE, false) == true) {
            CaptureHub.openRequested = true
        }
    }

    companion object {
        const val EXTRA_OPEN_GENERATION = "open_generation"
        const val EXTRA_OPEN_CAPTURE = "open_capture"
    }
}
