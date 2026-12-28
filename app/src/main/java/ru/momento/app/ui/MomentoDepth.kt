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
    val sun = .62f + Math.floorMod(seed, 23) * .01f
    val haze = when (Math.floorMod(seed, 3)) {
        1 -> Color(0xFF84906B)
        2 -> Color(0xFFAD7665)
        else -> colors.primary
    }
    Box(
        modifier.background(Brush.verticalGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            for ((x, y) in listOf(.12f to .28f, .22f to .18f, .29f to .34f, .48f to .12f, .91f to .42f)) {
                drawCircle(colors.onPrimaryContainer.copy(alpha = .8f), size.minDimension * .009f,
                    Offset(size.width * x, size.height * y))
            }
            drawCircle(
                color = colors.primary.copy(alpha = 0.22f),
                radius = size.minDimension * 0.18f,
                center = Offset(size.width * sun, size.height * 0.26f)
            )
            val farRidge = Path().apply {
                moveTo(0f, size.height * 0.72f)
                cubicTo(size.width * 0.30f, size.height * 0.20f, size.width * 0.60f,
                    size.height * 0.95f, size.width, size.height * 0.47f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(farRidge, haze.copy(alpha = 0.34f))
            val nearRidge = Path().apply {
                moveTo(0f, size.height * 0.85f)
                quadraticTo(size.width * 0.65f, size.height * 0.42f, size.width, size.height * 0.78f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(nearRidge, colors.primary.copy(alpha = 0.29f))
        }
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
