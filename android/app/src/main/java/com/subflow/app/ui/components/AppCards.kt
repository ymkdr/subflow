package com.subflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Card surface used across screens: translucent (so a custom backdrop shows
 * through) plus a hairline outline for depth without heavy shadows.
 */
@Composable
fun Modifier.appCard(shape: Shape = RoundedCornerShape(14.dp)): Modifier {
    val colors = MaterialTheme.colorScheme
    return this
        .background(colors.surface, shape)
        .border(1.dp, colors.outline.copy(alpha = 0.45f), shape)
}
