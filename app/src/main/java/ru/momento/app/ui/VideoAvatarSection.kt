package ru.momento.app.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ru.momento.app.data.LocalMoment

/** Session-local video avatar preview. Never uploads or publishes the chosen clip. */
@Composable
fun VideoAvatarSection(moments: List<LocalMoment>) {
    var chosenId by remember { mutableStateOf<String?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val eligible by produceState(emptyList<LocalMoment>(), moments) {
        value = withContext(Dispatchers.IO) {
            moments.filter { it.durationMillis in 2000L..5000L && it.file.isFile && it.file.length() > 0L }
        }
    }
    val chosen = eligible.firstOrNull { it.id == chosenId }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JournalHeading("Профиль", "Живой видеоаватар")
        Text("Выбери свой момент длительностью 2–5 секунд. Пока это только предпросмотр на этом устройстве.", style = MaterialTheme.typography.bodySmall)
        if (chosen != null) {
            key(chosen.id, lifecycle) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val view = remember { VideoView(context) }
                DisposableEffect(view) {
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        when (event) {
                            androidx.lifecycle.Lifecycle.Event.ON_STOP -> view.pause()
                            androidx.lifecycle.Lifecycle.Event.ON_START -> view.start()
                            else -> Unit
                        }
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }
                AndroidView(
                    factory = { view.apply {
                        setVideoURI(Uri.fromFile(chosen.file))
                        setOnPreparedListener { player ->
                            player.isLooping = true
                            player.setVolume(0f, 0f)
                            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) start()
                        }
                    } },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    onRelease = { it.stopPlayback() }
                )
            }
            TextButton(onClick = { chosenId = null }) { Text("Убрать видеоаватар") }
        }
        Button(onClick = { showPicker = true }, enabled = eligible.isNotEmpty()) {
            Text(if (chosen == null) "Выбрать видеоаватар" else "Сменить видеоаватар")
        }
        if (eligible.isEmpty()) Text("Сначала запиши момент продолжительностью 2–5 секунд.")
    }
    if (showPicker) {
        AlertDialog(
            icon = { JournalDialogLabel("Видеоаватар", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { showPicker = false },
            title = { Text("Выбери момент") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(eligible, key = { _, moment -> moment.id }) { index, moment ->
                        TextButton(onClick = { chosenId = moment.id; showPicker = false }) {
                            Text("Момент ${index + 1} · ${moment.durationMillis / 1000.0} с")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Закрыть") } }
        )
    }
}
