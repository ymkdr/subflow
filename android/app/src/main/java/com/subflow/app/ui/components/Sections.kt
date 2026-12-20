package com.subflow.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.subflow.app.ui.theme.SubFlowSpacing

/** Wrapping heading for TalkBack navigation. The parent owns section spacing. */
@Composable
fun SectionHeading(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Opaque group for related controls and summaries, even over a photo. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = SubFlowSpacing.cardPadding,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(SubFlowSpacing.withinGroup),
            content = content,
        )
    }
}

/**
 * Apply to the full-height content layer above a wallpaper, not to the image.
 * Use the resolved surface so a forced light theme keeps dark text legible.
 */
@Composable
fun Modifier.wallpaperScrim(enabled: Boolean): Modifier {
    if (!enabled) return this
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    return background(
        Brush.verticalGradient(
            0f to surface.copy(alpha = 0.78f),
            0.42f to surface,
            1f to surface,
        ),
    )
}
