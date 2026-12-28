package ru.momento.app.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.momento.app.data.LocalSpace
import kotlin.math.abs

@Composable
internal fun RoomCarousel(
    rooms: List<LocalSpace>,
    activeRoomId: String?,
    onOpen: (String) -> Unit,
    reduceMotion: Boolean = carouselMotionReduced(),
) {
    if (rooms.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = rooms.indexOfFirst { it.id == activeRoomId }.coerceAtLeast(0)) {
        rooms.size
    }
    val scope = rememberCoroutineScope()
    val animation = remember(reduceMotion) {
        if (reduceMotion) snap<Float>()
        else spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    fun select(page: Int) {
        val target = page.coerceIn(rooms.indices)
        scope.launch {
            if (reduceMotion) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target, animationSpec = animation)
        }
    }

    val settledPage = pagerState.settledPage.coerceIn(rooms.indices)
    HorizontalPager(
        state = pagerState,
        key = { rooms[it].id },
        contentPadding = PaddingValues(horizontal = if (rooms.size > 1) 28.dp else 0.dp),
        pageSpacing = 10.dp,
        verticalAlignment = Alignment.CenterVertically,
        flingBehavior = PagerDefaults.flingBehavior(state = pagerState, snapAnimationSpec = animation),
        modifier = Modifier.fillMaxWidth().clipToBounds()
            .testTag("room-carousel")
            .semantics { stateDescription = "${settledPage + 1} из ${rooms.size}" }
            .onPreviewKeyEvent { event ->
                val direction = when (event.key) {
                    Key.DirectionLeft -> if (rtl) 1 else -1
                    Key.DirectionRight -> if (rtl) -1 else 1
                    else -> 0
                }
                if (direction == 0) false
                else {
                    if (event.type == KeyEventType.KeyDown) select(pagerState.targetPage + direction)
                    true
                }
            }
            .focusable()
    ) { page ->
        val room = rooms[page]
        val visibility = when (room.visibility) {
            "PUBLIC" -> "Открытая"
            "LINK" -> "По ссылке"
            else -> "Личная"
        }
        Box(Modifier.testTag("room-card-${room.id}").graphicsLayer {
            if (!reduceMotion) {
                val relative = (pagerState.currentPage - page + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                val distance = abs(relative)
                cameraDistance = 32f * density
                rotationY = relative * (if (rtl) -5f else 5f)
                scaleX = 1f - 0.045f * distance
                scaleY = scaleX
                alpha = 1f - 0.12f * distance
            } else {
                rotationY = 0f
                scaleX = 1f
                scaleY = 1f
                alpha = 1f
            }
        }) {
            Card(
                onClick = {
                    if (pagerState.isScrollInProgress || page != settledPage) select(page)
                    else onOpen(room.id)
                },
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                RoomCoverArtwork(Modifier.fillMaxWidth().height(154.dp), room.name.hashCode()) {
                    Planetarium(SkyScene.SATURN, Modifier.fillMaxWidth().height(148.dp))
                    if (room.iconEmoji.isNotBlank()) {
                        Text(room.iconEmoji, style = MaterialTheme.typography.displaySmall)
                    } else {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null,
                            modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(room.name, style = MaterialTheme.typography.titleLarge)
                    if (room.description.isNotBlank()) {
                        Text(room.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Text("${room.topic} · $visibility", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (room.status == "PUBLISHED") "Опубликована" else "Черновик · хранится на устройстве",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (rooms.size > 1) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                enabled = pagerState.targetPage > 0,
                onClick = { select(pagerState.targetPage - 1) }
            ) { Text("Предыдущая") }
            TextButton(
                enabled = pagerState.targetPage < rooms.lastIndex,
                onClick = { select(pagerState.targetPage + 1) }
            ) { Text("Следующая") }
        }
    }
}

@Composable
internal fun carouselMotionReduced(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val setting = Settings.Global.ANIMATOR_DURATION_SCALE
    fun reduced() = Settings.Global.getFloat(resolver, setting, 1f) == 0f
    var value by remember(resolver) { mutableStateOf(reduced()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { value = reduced() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(setting), false, observer)
        value = reduced()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return value
}
