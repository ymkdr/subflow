package com.subflow.app.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.subflow.app.data.BackdropState
import kotlinx.coroutines.flow.MutableStateFlow

/** SF-B57: two palettes plus a follow-system default. */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色"),
}

/** Lets the activity recompose the theme when the setting changes. */
object ThemeHub {
    val mode = MutableStateFlow(ThemeMode.SYSTEM)
}

class AppearanceSettings(context: Context) {
    private val prefs = context.getSharedPreferences("subflow_appearance", Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = runCatching {
            ThemeMode.valueOf(prefs.getString(KEY_MODE, ThemeMode.SYSTEM.name)!!)
        }.getOrDefault(ThemeMode.SYSTEM)
        set(value) {
            prefs.edit().putString(KEY_MODE, value.name).apply()
            ThemeHub.mode.value = value
        }

    private companion object {
        const val KEY_MODE = "mode"
    }
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF002B66),
    primaryContainer = Color(0xFF3468AC),
    onPrimaryContainer = Color(0xFFEAF1FF),
    secondary = Color(0xFFB8C8E8),
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFE6E8EF),
    surface = Color(0xFF17181C),
    surfaceDim = Color(0xFF101115),
    surfaceBright = Color(0xFF373B44),
    surfaceContainerLowest = Color(0xFF101115),
    surfaceContainerLow = Color(0xFF17181C),
    surfaceContainer = Color(0xFF1E2026),
    surfaceContainerHigh = Color(0xFF252830),
    surfaceContainerHighest = Color(0xFF2E323B),
    onSurface = Color(0xFFE6E8EF),
    surfaceVariant = Color(0xFF25272E),
    onSurfaceVariant = Color(0xFFBFC4CF),
    outline = Color(0xFF3A3E47),
    outlineVariant = Color(0xFF2C2F36),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

// Use onSurface/onSurfaceVariant for text on tinted containers.
private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6FE4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9E4FF),
    onPrimaryContainer = Color(0xFF0B2B5B),
    secondary = Color(0xFF4A5A78),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF14161B),
    surface = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDDE2EB),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFBFE),
    surfaceContainer = Color(0xFFF2F5FA),
    surfaceContainerHigh = Color(0xFFECF0F6),
    surfaceContainerHighest = Color(0xFFE5EAF2),
    onSurface = Color(0xFF14161B),
    surfaceVariant = Color(0xFFE9ECF2),
    onSurfaceVariant = Color(0xFF5A6170),
    outline = Color(0xFFC9CFDA),
    outlineVariant = Color(0xFFDDE1E8),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

/**
 * Follow-system mode leans on the image tone (dark photo -> light text);
 * an explicit dark/light choice always wins so the theme chip is not dead.
 */
fun resolveDarkTheme(
    mode: ThemeMode,
    backdrop: BackdropState,
    systemDark: Boolean,
): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> if (backdrop.active) backdrop.dark else systemDark
}

@Composable
fun SubFlowTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    backdrop: BackdropState = BackdropState(),
    content: @Composable () -> Unit,
) {
    val dark = resolveDarkTheme(mode, backdrop, isSystemInDarkTheme())
    val base = if (dark) DarkColors else LightColors
    val colors = if (backdrop.active) {
        // Keep surfaceContainer opaque for sheets and grouped content.
        base.copy(
            background = Color.Transparent,
            surface = base.surface.copy(alpha = 0.88f),
            surfaceContainerLow = base.surfaceContainerLow.copy(alpha = 0.92f),
            surfaceVariant = base.surfaceVariant.copy(alpha = 0.80f),
        )
    } else {
        base
    }
    MaterialTheme(
        colorScheme = colors,
        typography = SubFlowTypography,
        shapes = SubFlowShapes,
        content = content,
    )
}
