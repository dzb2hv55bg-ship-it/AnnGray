package ru.momento.app.ui

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ArchiveThumbnails {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    suspend fun load(file: File): Bitmap? = withContext(decoder) {
        if (!file.isFile) return@withContext null
        val key = "${file.absolutePath}:${file.length()}:${file.lastModified()}"
        cache.get(key)?.let { return@withContext it }
        val thumbnail = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(file, Size(384, 384), null)
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Video.Thumbnails.MINI_KIND)
            }
        } catch (_: Exception) {
            null
        }
        thumbnail?.also { cache.put(key, it) }
    }

    private companion object {
        val decoder = Dispatchers.IO.limitedParallelism(2)
    }
}

@Composable
internal fun ArchiveMomentPreview(file: File, thumbnails: ArchiveThumbnails, onPlay: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, file.absolutePath, thumbnails) {
        value = thumbnails.load(file)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().height(180.dp)
            .clickable(role = Role.Button, onClickLabel = "Воспроизвести момент", onClick = onPlay),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Box(contentAlignment = Alignment.Center) {
            bitmap?.let {
                Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            }
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface) {
                Text("Смотреть", modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}

@Composable
internal fun ArchiveMomentPlayer(
    file: File,
    title: String,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onDismiss: () -> Unit,
    onEnded: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(context) {
        ExoPlayer.Builder(context).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).build()
    }
    val original by produceState<File?>(null, file) {
        value = null
        value = withContext(Dispatchers.IO) { ru.momento.app.data.LocalMomentDatabase.originalOf(file).takeIf { it.isFile } }
    }
    var compare by remember(file) { mutableStateOf(false) }
    val source = if (compare) original ?: file else file
    val advance by rememberUpdatedState(onEnded)
    var failedPath by remember(player) { mutableStateOf<String?>(null) }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) advance?.invoke()
            }

            override fun onPlayerError(error: PlaybackException) {
                failedPath = player.currentMediaItem?.mediaId
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycle.addObserver(observer)
        player.addListener(listener)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(player, source.absolutePath) {
        failedPath = null
        player.setMediaItem(MediaItem.Builder().setUri(Uri.fromFile(source)).setMediaId(source.absolutePath).build())
        player.prepare()
        player.playWhenReady = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }
    AlertDialog(
        icon = { JournalDialogLabel("Личный архив", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black,
                    contentColor = Color.White
                ) {
                    if (failedPath == source.absolutePath) {
                        Box(Modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                            Text("Видео недоступно или повреждено.")
                        }
                    } else AndroidView(
                        factory = { PlayerView(it).apply {
                            this.player = player
                        } },
                        onRelease = { it.player = null },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (original != null) {
                    TextButton(onClick = { compare = !compare }) {
                        Text(if (compare) "Смотреть с фильтром" else "Смотреть оригинал")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
                        Text("Предыдущий")
                    }
                    TextButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
                        Text("Следующий")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}
