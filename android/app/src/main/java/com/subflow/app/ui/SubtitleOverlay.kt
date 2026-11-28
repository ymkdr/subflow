package com.subflow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subflow.app.data.SubtitleCue
import com.subflow.app.data.SubtitleStyle

@Composable
fun SubtitleOverlay(
    cue: SubtitleCue?,
    style: SubtitleStyle,
    modifier: Modifier = Modifier,
) {
    val text = cue?.displayText(style.displayMode).orEmpty()
    if (text.isBlank()) return

    Text(
        text = text,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(
                color = Color.Black.copy(alpha = style.backgroundAlpha),
                shape = RoundedCornerShape(6.dp),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = Color.White.copy(alpha = style.textAlpha),
        fontSize = style.fontSizeSp.sp,
        lineHeight = (style.fontSizeSp * 1.35f).sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge.copy(
            shadow = Shadow(
                color = Color.Black,
                offset = Offset(0f, 2f),
                blurRadius = 6f,
            ),
        ),
    )
}
