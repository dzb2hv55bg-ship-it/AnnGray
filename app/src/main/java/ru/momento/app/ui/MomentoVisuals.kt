package ru.momento.app.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * MOMENTO visual polish library (28 ideas from analog apps).
 * Dependency-free primitives: pulsing record button, progress ring,
 * shimmer skeleton, story ring, streak flame, confetti, empty states,
 * gradient accents, haptics helper.
 */
internal object MomentoPalette {
    val gradientPrimary = listOf(Color(0xFFB98257), Color(0xFFBE7B5F))
    val gradientWarm = listOf(Color(0xFFB98257), Color(0xFFD9A67E))
    val storyRing = listOf(Color(0xFFB98257), Color(0xFFD9A67E), Color(0xFFBE7B5F))
    val flame = Color(0xFFBE7B5F)
}

/** 1. Breathing (pulsing) record button like Snapchat. */
@Composable
internal fun MomentoPulsingRecordButton(isRecording: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val scale by infinite.animateFloat(
        initialValue = 1f, targetValue = if (isRecording) 1.15f else 1.08f,
        animationSpec = infiniteRepeatable(tween(900, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "pulseScale"
    )
    Box(modifier.size(74.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().scale(scale).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)))
        FilledIconButton(onClick = onClick, modifier = Modifier.size(62.dp), shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)) {
            Text(if (isRecording) "■" else "●", color = Color.White,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

/** 2. Progress ring around the record button showing the 5s limit. */
@Composable
internal fun MomentoRecordProgressRing(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.size(86.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize(), strokeWidth = 4.dp,
            color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
    }
}

/** 9. Shimmer skeleton placeholder while content loads. */
@Composable
internal fun MomentoShimmerCard(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val alpha by infinite.animateFloat(0.35f, 0.75f,
        infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "shimmerAlpha")
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(MomentoTokens.cardRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline.copy(alpha = alpha)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.6f).height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = alpha)))
                Box(Modifier.fillMaxWidth(0.9f).height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = alpha)))
            }
        }
    }
}

/** 14. Story-style activity ring around a room avatar. */
@Composable
internal fun MomentoStoryRing(hasNew: Boolean, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        if (hasNew) {
            val infinite = rememberInfiniteTransition(label = "ring")
            val rotate by infinite.animateFloat(0f, 360f,
                infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "ringRot")
            Box(Modifier.fillMaxSize().rotate(rotate)
                .background(Brush.sweepGradient(MomentoPalette.storyRing), CircleShape))
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape))
        }
        Box(Modifier.fillMaxSize().padding(4.dp), content = content)
    }
}

/** 18. Streak flame badge. */
@Composable
internal fun MomentoStreakBadge(days: Int, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, modifier = modifier) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🔥", style = MaterialTheme.typography.titleSmall)
            Text("$days", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** 19. Confetti burst on achievement unlock. */
@Composable
internal fun MomentoConfettiBurst(visible: Boolean, modifier: Modifier = Modifier) {
    if (!visible) return
    val infinite = rememberInfiniteTransition(label = "confetti")
    val progress by infinite.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "confettiP")
    val colors = listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77), Color(0xFF4D96FF))
    Box(modifier.fillMaxSize()) {
        colors.forEachIndexed { i, c ->
            val angle = (i * 90 + progress * 360)
            Box(Modifier.offset(x = (40 * kotlin.math.sin(Math.toRadians(angle.toDouble()))).dp,
                y = (40 * kotlin.math.cos(Math.toRadians(angle.toDouble())) * (1 - progress)).dp)
                .size((10 - 6 * progress).dp).background(c, RoundedCornerShape(3.dp)))
        }
    }
}

/** 20. Beautiful empty state with emoji, text and action. */
@Composable
internal fun MomentoEmptyState(emoji: String, title: String, message: String,
                               actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val infinite = rememberInfiniteTransition(label = "empty")
        val dy by infinite.animateFloat(-6f, 6f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "dy")
        Text(emoji, style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.offset(y = dy.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(message, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, shape = RoundedCornerShape(50)) { Text(actionLabel) }
        }
    }
}

/** 27. Gradient accent header/banner. */
@Composable
internal fun MomentoGradientBanner(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(120.dp)
        .background(Brush.linearGradient(MomentoPalette.gradientPrimary), RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    }
}

/** 16. "Recording now" pulsing dot indicator. */
@Composable
internal fun MomentoLiveDot(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "live")
    val alpha by infinite.animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "liveA")
    Box(modifier.size(10.dp).background(Color(0xFFFF3B30).copy(alpha = alpha), CircleShape))
}
