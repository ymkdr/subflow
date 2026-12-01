package com.subflow.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.subflow.app.data.BackdropState

/**
 * Draws the user's image behind everything (SF-B58).
 *
 * Animated GIF/WebP works through Coil's decoders; a vertical scrim keeps
 * text readable no matter how busy the picture is.
 *
 * The content is ALWAYS inside the same Box, even when no image is active.
 * Previously the inactive branch called content() directly, so switching a
 * wallpaper on/off changed the composition structure and threw away the
 * navigation state (the app jumped back to Home).
 */
@Composable
fun AppBackdrop(
    state: BackdropState,
    scrimDark: Boolean,
    content: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        if (state.active) {
            val imageLoader = rememberAppImageLoader()
            val scrim = if (scrimDark) {
                listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.68f))
            } else {
                listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.72f))
            }
            AsyncImage(
                model = state.uri,
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (Build.VERSION.SDK_INT >= 31) {
                            Modifier.blur(state.blur.dp)
                        } else {
                            Modifier
                        },
                    ),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(scrim)),
            )
        }
        content()
    }
}
