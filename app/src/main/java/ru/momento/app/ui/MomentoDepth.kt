package ru.momento.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/** Original, static artwork for rooms without a media cover. */
@Composable
internal fun RoomCoverArtwork(modifier: Modifier = Modifier, seed: Int = 0, content: @Composable BoxScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.nightSky(colors, seed, true), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
internal fun TactileDisc(color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.background(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)),
            CircleShape,
        ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f))),
                CircleShape
            ),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}
