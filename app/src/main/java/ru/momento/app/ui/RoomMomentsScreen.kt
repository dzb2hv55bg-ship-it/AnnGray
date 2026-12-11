package ru.momento.app.ui

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import ru.momento.app.data.LocalSpace
import ru.momento.app.data.RoomMomentLink

/** Offline-only room editor. Never publishes local videos without server consent. */
@Composable
fun RoomMomentsScreen(
    room: LocalSpace,
    moments: List<LocalMoment>,
    links: List<RoomMomentLink>,
    onRemove: (String) -> Unit,
    onSeries: (String, String) -> Unit,
    onPlay: () -> Unit,
    onRecord: () -> Unit,
    onPublish: () -> Unit,
    onBack: () -> Unit
) {
    val momentsById = remember(moments.toList()) { moments.associateBy { it.id } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { TextButton(onClick = onBack) { Text("Назад к комнатам") } }
        item { Text(room.name, style = MaterialTheme.typography.headlineSmall) }
        item {
            Text("${room.topic} · ${links.size} моментов · ${if (room.status == "DRAFT") "Черновик" else room.status}")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRecord) { Text("Записать момент") }
                OutlinedButton(onClick = onPlay, enabled = links.any { it.momentId in momentsById }) {
                    Text("Смотреть")
                }
            }
        }
        if (room.visibility == "PUBLIC") {
            item {
                Button(onClick = onPublish, enabled = links.isNotEmpty() && !room.publicationRequested) {
                    Text(when {
                        room.status == "PUBLISHED" -> "Опубликовать новые моменты"
                        room.publicationRequested -> "Ожидает публикации"
                        else -> "Опубликовать открытый влог"
                    })
                }
            }
        }
        if (links.isEmpty()) {
            item {
                MomentoEmptyState(
                    emoji = "🎥",
                    title = "В комнате пока нет моментов",
                    message = "Запиши первый живой момент — он появится здесь."
                )
            }
        }
        items(links, key = { it.momentId }) { link ->
            val moment = momentsById[link.momentId]
            if (moment != null) Card(onClick = onPlay, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Момент ${link.position + 1} · ${moment.durationMillis / 1000.0} сек")
                    Text(link.series, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onSeries(link.momentId, nextSeries(link.series)) }) { Text("Серия +") }
                        TextButton(onClick = { onRemove(link.momentId) }) { Text("Убрать") }
                    }
                }
            }
        }
        item {
            Text(
                "Только живая запись камерой. Моменты идут в хронологическом порядке. Публикация выполняется только по явному подтверждению.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Text(
                "Напоминания настраиваются в профиле: пять случайных сигналов на аккаунт, а не на комнату.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun nextSeries(series: String): String {
    val current = Regex("^День (\\d+)$").matchEntire(series)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return "День ${current + 1}"
}

/** One player per room; clips are chronological, never auto-played simultaneously. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MomentPlaylistPlayer(playlistId: String, title: String, moments: List<LocalMoment>, onBack: () -> Unit) {
    val context = LocalContext.current
    val ordered = remember(moments) { moments.sortedWith(compareBy<LocalMoment> { it.capturedAtMillis }.thenBy { it.id }) }
    var index by remember(playlistId) { mutableIntStateOf(0) }
    var playing by remember(playlistId) { mutableStateOf(true) }
    var muted by remember(playlistId) { mutableStateOf(true) }
    var error by remember(playlistId) { mutableStateOf<String?>(null) }
    val player = remember(context, playlistId) { ExoPlayer.Builder(context).build() }
    val lastIndex by rememberUpdatedState(ordered.lastIndex)
    var firstFrameRendered by remember(player) { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (index < lastIndex) index++ else playing = false
                }
            }
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }
            override fun onPlayerError(exception: androidx.media3.common.PlaybackException) {
                error = "Не удалось воспроизвести момент"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(ordered, index, player) {
        val moment = ordered.getOrNull(index)
        firstFrameRendered = false
        error = null
        if (moment == null) player.clearMediaItems()
        else {
            val file = java.io.File(moment.localPath)
            if (!file.isFile) { error = "Видео отсутствует на устройстве"; player.clearMediaItems() }
            else {
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                player.prepare()
                player.playWhenReady = playing
            }
        }
    }
    LaunchedEffect(playing, muted, player) {
        player.playWhenReady = playing
        player.volume = if (muted) 0f else 1f
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text("Момент ${if (ordered.isEmpty()) 0 else index + 1} из ${ordered.size}")
        if (ordered.isEmpty()) Text("Нет доступных видео") else {
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; this.player = player } },
                update = { it.player = player },
                modifier = Modifier.fillMaxWidth().weight(1f)
                    .testTag(if (firstFrameRendered) "room-video-rendered" else "room-video-buffering")
                    .pointerInput(index, ordered.size) {
                    var drag = 0f
                    detectHorizontalDragGestures(onHorizontalDrag = { _, amount -> drag += amount }, onDragEnd = {
                        if (drag < -60 && index < ordered.lastIndex) index++
                        if (drag > 60 && index > 0) index--
                        drag = 0f
                    })
                }
            )
            LinearProgressIndicator(progress = { (index + 1).toFloat() / ordered.size }, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (error != null) TextButton(onClick = { error = null; player.prepare(); player.playWhenReady = true; playing = true }) { Text("Повторить") }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                IconButton(onClick = { index-- }, enabled = index > 0) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Предыдущий момент")
                }
                Button(onClick = {
                    if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
                    playing = !playing
                }) { Text(if (playing) "Пауза" else "Играть") }
                IconButton(onClick = { index++ }, enabled = index < ordered.lastIndex) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Следующий момент")
                }
                IconButton(onClick = { muted = !muted }) {
                    Icon(
                        if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = if (muted) "Включить звук" else "Выключить звук"
                    )
                }
            }
        }
        TextButton(onClick = onBack) { Text("Закрыть просмотр") }
    }
}
