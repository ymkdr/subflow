package com.subflow.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.subflow.app.data.CaptureHub
import com.subflow.app.data.GenerationHub
import com.subflow.app.ui.SubFlowApp
import com.subflow.app.ui.theme.SubFlowTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleOpenGenerationIntent(intent)
        enableEdgeToEdge()
        setContent {
            SubFlowTheme {
                SubFlowApp()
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