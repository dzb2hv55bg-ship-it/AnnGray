package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteCapsule

/** Read-only until video upload produces server-side moment IDs. */
@Composable
fun CapsulesScreen(accessToken: String, client: MomentoApiClient, accountId: String, moments: List<ru.momento.app.data.LocalMoment>) {
    val scope = rememberCoroutineScope()
    var capsules by remember(accessToken) { mutableStateOf<List<RemoteCapsule>>(emptyList()) }
    var busy by remember(accessToken) { mutableStateOf(true) }
    var error by remember(accessToken) { mutableStateOf<String?>(null) }
    var refresh by remember(accessToken) { mutableIntStateOf(0) }
    var pendingCancel by remember { mutableStateOf<RemoteCapsule?>(null) }

    LaunchedEffect(accessToken, refresh) {
        busy = true
        error = null
        runCatching { withContext(Dispatchers.IO) { client.listCapsules(accessToken) } }
            .onSuccess { capsules = it }
            .onFailure { error = "Не удалось загрузить капсулы. Проверь подключение к серверу." }
        busy = false
    }
    pendingCancel?.let { capsule ->
        AlertDialog(
            onDismissRequest = { pendingCancel = null },
            title = { Text("Отменить капсулу?") },
            text = { Text("Капсула будет отменена. Сам видеомомент останется в архиве.") },
            confirmButton = { TextButton(onClick = {
                pendingCancel = null
                scope.launch {
                    busy = true
                    runCatching { client.cancelCapsule(accessToken, capsule.id) }
                        .onSuccess { refresh++ }
                        .onFailure { error = "Не удалось отменить капсулу."; busy = false }
                }
            }) { Text("Отменить капсулу") } },
            dismissButton = { TextButton(onClick = { pendingCancel = null }) { Text("Назад") } }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Капсула времени", style = MaterialTheme.typography.headlineSmall)
                Text("Сохраняй короткие видеомоменты на будущее. Открытие — не раньше чем через год.")
                Text("Создание капсул появится после синхронизации видео с сервером.", style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedButton(onClick = { refresh++ }, enabled = !busy) { Text("Обновить") }
            }
        }
        item { LocalCapsulesSection(accountId, moments) }
        if (!busy && error == null && capsules.isEmpty()) item { Text("Пока нет капсул времени") }
        items(capsules, key = { it.id }) { capsule ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (capsule.unlocked) "Капсула открыта" else "Капсула закрыта")
                    Text("Дата открытия: ${capsule.releaseAt.take(10)}")
                    if (!capsule.unlocked) {
                        TextButton(onClick = { pendingCancel = capsule }, enabled = !busy) {
                            Text("Отменить")
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun LocalCapsulesSection(accountId: String, moments: List<ru.momento.app.data.LocalMoment>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var refresh by remember(accountId) { mutableIntStateOf(0) }
    val local = remember(accountId, refresh) { ru.momento.app.data.LocalCapsuleStore.list(context, accountId) }
    var showCreate by remember(accountId) { mutableStateOf(false) }
    var playingId by remember(accountId) { mutableStateOf<String?>(null) }
    val latest = moments.filter { it.file.isFile }.maxByOrNull { it.capturedAtMillis }
    val playing = moments.firstOrNull { it.id == playingId }?.file?.takeIf { it.isFile }
    if (playing != null) androidx.compose.ui.window.Dialog(onDismissRequest = { playingId = null }) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { androidContext -> android.widget.VideoView(androidContext).apply {
                setVideoURI(android.net.Uri.fromFile(playing))
                setMediaController(android.widget.MediaController(androidContext))
                start()
            } },
            onReset = null,
            onRelease = { it.stopPlayback() },
            modifier = Modifier.fillMaxWidth().height(260.dp)
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Локальные капсулы", style = MaterialTheme.typography.titleLarge)
        Text("Запечатай момент с устройства — откроется только в назначенную дату.",
            style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { showCreate = true }, enabled = latest != null) { Text("+ Запечатать момент") }
        local.forEach { capsule ->
            val now = remember { System.currentTimeMillis() }
            val ready = capsule.openAt <= now
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(capsule.title, style = MaterialTheme.typography.titleMedium)
                    Text("Открытие: ${java.text.SimpleDateFormat("dd.MM.yyyy", LocalConfiguration.current.locales[0]).format(java.util.Date(capsule.openAt))}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (ready && !capsule.opened) {
                        Button(onClick = { ru.momento.app.data.LocalCapsuleStore.markOpened(context, accountId, capsule.id); refresh++ }) {
                            Text("🔓 Вскрыть капсулу")
                        }
                    } else if (!ready) {
                        val days = ((capsule.openAt - now) / 86_400_000L) + 1
                        Text("Запечатано ещё $days дн.", style = MaterialTheme.typography.bodyMedium)
                    } else if (moments.any { it.id == capsule.momentId && it.file.isFile }) {
                        TextButton(onClick = { playingId = capsule.momentId }) { Text("Смотреть момент") }
                    } else {
                        Text("Видео отсутствует на устройстве.", style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = { ru.momento.app.data.LocalCapsuleStore.delete(context, accountId, capsule.id); refresh++ }) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (local.isEmpty() && !showCreate) Text("Локальных капсул пока нет",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (showCreate && latest != null) LocalCapsuleCreateDialog(accountId, latest.id, onDismiss = { showCreate = false }, onCreated = { showCreate = false; refresh++ })
}

@Composable
private fun LocalCapsuleCreateDialog(accountId: String, momentId: String, onDismiss: () -> Unit, onCreated: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var title by remember { mutableStateOf("") }
    var years by remember { mutableStateOf(1f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая капсула") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Название") })
                Text("Открыть через: ${years.toInt()} г.")
                Slider(value = years, onValueChange = { years = it }, valueRange = 1f..10f, steps = 8)
                Text("Капсула возьмёт последний записанный момент с устройства.",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val openAt = System.currentTimeMillis() + (years.toLong() * 365 * 86_400_000L)
                ru.momento.app.data.LocalCapsuleStore.create(context, accountId, momentId, title.ifBlank { "Капсула времени" }, openAt)
                onCreated()
            }) { Text("Запечатать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
