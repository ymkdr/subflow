package com.subflow.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SubFlowColors = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF002B66),
    secondary = Color(0xFFB8C8E8),
    background = Color(0xFF0E0E10),
    onBackground = Color(0xFFE6E8EF),
    surface = Color(0xFF17181C),
    onSurface = Color(0xFFE6E8EF),
    surfaceVariant = Color(0xFF25272E),
    onSurfaceVariant = Color(0xFFBFC4CF),
)

@Composable
fun SubFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SubFlowColors,
        content = content,
    )
}
