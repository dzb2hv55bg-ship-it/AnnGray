package ru.momento.app.ui

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import ru.momento.app.data.LocalSpace
import ru.momento.app.data.LocalSpaceDatabase
import ru.momento.app.data.CachedRemoteMoment
import ru.momento.app.data.RoomMomentLink
import ru.momento.app.data.RemoteRoomCache
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.MomentoApiException
import ru.momento.app.network.RemoteMoment
import ru.momento.app.network.TimelineCursor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Room editor. Server role management is available only for authenticated, server-synced rooms. */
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
    onBack: () -> Unit,
    reactions: Map<String, List<String>> = emptyMap(),
    reactionCounts: Map<String, List<ru.momento.app.network.RemoteReactionCount>> = emptyMap(),
    chat: List<Pair<String, Long>> = emptyList(),
    onReact: (String, String) -> Unit = { _, _ -> },
    onSendChat: (String) -> Unit = {},
    pinned: List<String> = emptyList(),
    comments: Map<String, List<String>> = emptyMap(),
    capsules: List<Triple<String, String, Long>> = emptyList(),
    onPin: (String) -> Unit = {},
    onComment: (String, String) -> Unit = { _, _ -> },
    onComplaint: (String) -> Unit = {},
    onInvite: () -> Unit = {},
    onCapsule: (String) -> Unit = {},
    remoteRoomId: String? = null,
    accessToken: String? = null,
    apiClient: MomentoApiClient? = null,
    cacheNamespace: String = "default",
    localSpacesDatabase: LocalSpaceDatabase? = null
) {
    val reminderContext = LocalContext.current
    var reminderTarget by remember(room.id) {
        mutableStateOf(ru.momento.app.data.RoomAlarmScheduler.recordingTarget(reminderContext)?.first == room.id)
    }
    LaunchedEffect(room.id) {
        reminderTarget = ru.momento.app.data.RoomAlarmScheduler.recordingTarget(reminderContext)?.first == room.id
    }
    var pinnedMomentIds by remember(room.id) { mutableStateOf(pinned.toSet()) }
    var pinError by remember(room.id) { mutableStateOf<String?>(null) }
    var canPinMoments by remember(room.id) { mutableStateOf(false) }
    val pinScope = rememberCoroutineScope()
    LaunchedEffect(pinned, remoteRoomId, accessToken, apiClient, moments) {
        if (remoteRoomId.isNullOrBlank() || accessToken.isNullOrBlank() || apiClient == null) {
            pinnedMomentIds = pinned.toSet()
            canPinMoments = true
        } else {
            runCatching { apiClient.listPinnedRoomMomentIds(accessToken, remoteRoomId) }
                .onSuccess { result ->
                    val remoteIds = result.ids
                    pinnedMomentIds = moments.filter { it.remoteMomentId?.let(remoteIds::contains) == true }.map { it.id }.toSet()
                    canPinMoments = result.canPin
                    pinError = null
                }
                .onFailure { pinError = it.message ?: "Не удалось загрузить закреплённые моменты" }
        }
    }
    var remoteTimeline by remember(room.id, remoteRoomId) { mutableStateOf(emptyList<RemoteMoment>()) }
    var remoteCursor by remember(room.id, remoteRoomId) { mutableStateOf<TimelineCursor?>(null) }
    var remoteLoading by remember(room.id, remoteRoomId) { mutableStateOf(false) }
    var remoteError by remember(room.id, remoteRoomId) { mutableStateOf<String?>(null) }
    var downloadingRemoteId by remember(room.id, remoteRoomId) { mutableStateOf<String?>(null) }
    var selectedRemotePlayback by remember(room.id, remoteRoomId) { mutableStateOf<Pair<RemoteMoment, java.io.File>?>(null) }
    var remoteCacheLoaded by remember { mutableStateOf(false) }
    val remoteScope = rememberCoroutineScope()
    val remoteCache = remember(reminderContext.filesDir, cacheNamespace, remoteRoomId) {
        remoteRoomId?.let { RemoteRoomCache(reminderContext.filesDir, cacheNamespace, it) }
    }
    var inviteShareError by remember(room.id) { mutableStateOf<String?>(null) }
    val inviteShareScope = rememberCoroutineScope()
    fun shareRoomInvite(message: String) {
        val token = accessToken
        val roomId = remoteRoomId
        val client = apiClient
        if (token.isNullOrBlank() || roomId.isNullOrBlank() || client == null) {
            onInvite()
            return
        }
        inviteShareScope.launch {
            inviteShareError = null
            runCatching { client.createInvite(token, roomId) }
                .onSuccess { invite ->
                    val shareText = "$message\n\nСсылка для вступления: ${invite.inviteUrl}"
                    val sendIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                    }
                    runCatching {
                        reminderContext.startActivity(android.content.Intent.createChooser(sendIntent, "Пригласить в MOMENTO"))
                    }.onFailure { error -> inviteShareError = error.message ?: "Не удалось открыть меню отправки" }
                }
                .onFailure { error -> inviteShareError = error.message ?: "Не удалось создать приглашение" }
        }
    }
    fun loadRemoteTimeline(reset: Boolean) {
        val token = accessToken
        val roomId = remoteRoomId
        val client = apiClient
        if (token.isNullOrBlank() || roomId.isNullOrBlank() || client == null ||
            !remoteCacheLoaded || remoteLoading || downloadingRemoteId != null
        ) return
        remoteLoading = true
        remoteScope.launch {
            try {
                val page = client.getSpaceTimeline(token, roomId, if (reset) null else remoteCursor, 50)
                remoteTimeline = (if (reset) page.items else remoteTimeline + page.items).distinctBy { it.id }
                remoteCursor = page.nextCursor
                localSpacesDatabase?.let { database ->
                    withContext(Dispatchers.IO) {
                        database.cacheRemoteMoments(room.id, page.items.map { remote ->
                            CachedRemoteMoment(remote.id, remote.ownerId, remote.capturedAt, remote.durationMs,
                                remote.caption, remote.authorDisplayName)
                        }, replace = reset)
                    }
                }
                remoteError = null
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error is MomentoApiException && error.statusCode == 403) {
                    remoteTimeline = emptyList()
                    remoteCursor = null
                    selectedRemotePlayback = null
                    remoteError = "Доступ к общей шкале комнаты закрыт"
                    val cleared = withContext(Dispatchers.IO) {
                        val timeline = runCatching { localSpacesDatabase?.clearCachedRemoteMoments(room.id) }
                        val videos = runCatching { remoteCache?.clear() }
                        timeline.isSuccess && videos.isSuccess
                    }
                    if (!cleared) remoteError = "Доступ закрыт. Нажми «Обновить», чтобы повторить очистку кеша."
                } else {
                    remoteError = error.message ?: "Не удалось загрузить общую шкалу комнаты"
                }
            } finally {
                remoteLoading = false
            }
        }
    }
    LaunchedEffect(room.id, remoteRoomId, localSpacesDatabase) {
        remoteTimeline = withContext(Dispatchers.IO) {
            localSpacesDatabase?.cachedRemoteMoments(room.id)?.map { cached ->
                RemoteMoment(cached.id, cached.ownerId, cached.capturedAt, cached.durationMs,
                    cached.caption, cached.authorDisplayName)
            }.orEmpty()
        }
        remoteCacheLoaded = true
    }
    LaunchedEffect(remoteCacheLoaded, accessToken, apiClient) {
        if (remoteCacheLoaded) loadRemoteTimeline(reset = true)
    }
    fun openRemoteMoment(moment: RemoteMoment) {
        if (remoteLoading || downloadingRemoteId != null || remoteTimeline.none { it.id == moment.id }) return
        val cacheFile = remoteCache?.video(moment.id)
        if (cacheFile == null) {
            remoteError = "Некорректный идентификатор видео комнаты"
            return
        }
        downloadingRemoteId = moment.id
        remoteScope.launch {
            runCatching {
                if (cacheFile.isFile && cacheFile.length() > 0L) cacheFile
                else {
                    val token = accessToken ?: throw IllegalStateException("Для первой загрузки нужен вход в аккаунт")
                    val client = apiClient ?: throw IllegalStateException("Сервер недоступен")
                    check(cacheFile.parentFile?.mkdirs() == true || cacheFile.parentFile?.isDirectory == true) {
                        "Не удалось подготовить локальный кеш"
                    }
                    client.downloadMomentVideo(token, moment.id, cacheFile)
                }
            }.onSuccess { file ->
                selectedRemotePlayback = moment to file
                remoteError = null
            }.onFailure { error ->
                if (error is CancellationException) throw error
                remoteError = error.message ?: "Не удалось загрузить видео участника"
            }
            downloadingRemoteId = null
        }
    }
    var customEmojis by remember(room.id, accessToken) { mutableStateOf(emptyList<ru.momento.app.network.RemoteCustomEmoji>()) }
    var customEmojiError by remember(room.id) { mutableStateOf<String?>(null) }
    var customEmojiBitmaps by remember(room.id) { mutableStateOf<Map<String, android.graphics.Bitmap>>(emptyMap()) }
    LaunchedEffect(room.id, accessToken, apiClient) {
        if (!accessToken.isNullOrBlank() && apiClient != null) {
            runCatching { apiClient.listCustomEmojis(accessToken) }
                .onSuccess { visible ->
                    customEmojis = visible.items.filter { emoji -> emoji.moderation == "VISIBLE" }
                    val token = accessToken
                    val client = apiClient
                    if (!token.isNullOrBlank() && client != null) {
                        val loaded = linkedMapOf<String, android.graphics.Bitmap>()
                        customEmojis.take(25).forEach { emoji ->
                            runCatching { client.downloadCustomEmojiImage(token, emoji.id) }
                                .getOrNull()?.let { loaded[emoji.id] = it }
                        }
                        customEmojiBitmaps = customEmojiBitmaps + loaded
                    }
                }
                .onFailure { customEmojiError = it.message ?: "Не удалось загрузить эмодзи" }
        } else customEmojis = emptyList()
    }
    LaunchedEffect(reactionCounts, accessToken, apiClient) {
        val token = accessToken
        val client = apiClient
        if (!token.isNullOrBlank() && client != null) {
            val missingIds = reactionCounts.values.flatten().mapNotNull { it.customEmojiId }
                .distinct().filterNot { customEmojiBitmaps.containsKey(it) }
            if (missingIds.isNotEmpty()) {
                val loaded = linkedMapOf<String, android.graphics.Bitmap>()
                missingIds.take(100).forEach { emojiId ->
                    runCatching { client.downloadCustomEmojiImage(token, emojiId) }
                        .getOrNull()?.let { loaded[emojiId] = it }
                }
                if (loaded.isNotEmpty()) customEmojiBitmaps = (customEmojiBitmaps + loaded).entries.toList().takeLast(125).associate { it.key to it.value }
            }
        }
    }
    var showRoles by remember(room.id) { mutableStateOf(false) }
    var showFilm by remember(room.id) { mutableStateOf(false) }
    var showPins by remember(room.id) { mutableStateOf(false) }
    val byId = remember(moments) { moments.associateBy { it.id } }
    var chatInput by androidx.compose.runtime.saveable.rememberSaveable(room.id) { mutableStateOf("") }
    if (!remoteRoomId.isNullOrBlank() && !accessToken.isNullOrBlank() && apiClient != null) {
        if (showRoles) RoomRolesDialog(accessToken, remoteRoomId, apiClient) { showRoles = false }
        if (showFilm) RoomFilmDialog(accessToken, remoteRoomId, room.name, moments, links, apiClient) { showFilm = false }
        if (showPins) RoomPinnedMomentsDialog(accessToken,remoteRoomId,moments,links,apiClient) { showPins = false }
    }
    selectedRemotePlayback?.let { (moment, file) ->
        RemoteMomentPlayerDialog(
            roomName = room.name,
            moment = moment,
            file = file,
            onDismiss = { selectedRemotePlayback = null }
        )
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "room-header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                JournalHeading("Комната", room.name, "Моментов · ${links.size}")
                Text(room.topic + if (room.status == "DRAFT") " · Черновик" else " · " + room.status)
                Text("Только живая запись камерой. Моменты идут в хронологическом порядке. Публикация выполняется только по явному подтверждению.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRecord) { Text("Записать момент") }
                    OutlinedButton(onClick = onPlay, enabled = links.isNotEmpty()) { Text("Смотреть") }
                }
                if (room.visibility == "PUBLIC") {
                    Button(onClick = onPublish, enabled = links.isNotEmpty() && !room.publicationRequested) {
                        Text(if (room.status == "PUBLISHED") "Опубликовать новые моменты" else if (room.publicationRequested) "Ожидает публикации" else "Опубликовать открытый влог")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val next = !reminderTarget
                        ru.momento.app.data.RoomAlarmScheduler.selectRecordingTarget(
                            reminderContext,
                            if (next) room.id else null,
                            if (next) room.name else null
                        )
                        reminderTarget = next
                    }) {
                        Text(if (reminderTarget) "🔔 Эта комната выбрана для напоминаний" else "🔔 Выбрать для напоминаний")
                    }
                }
                Text("Частоту и время напоминаний можно изменить в профиле. Одновременно выбирается одна комната для записи.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                pinError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (pinnedMomentIds.isNotEmpty()) Text("📌 Закреплено важных моментов: ${pinnedMomentIds.size}", style = MaterialTheme.typography.labelLarge)
                if (links.isEmpty()) MomentoEmptyState(emoji = "🎥", title = "В комнате пока нет моментов",
                    message = "Запиши первый живой момент — он появится здесь.", actionLabel = "Записать", onAction = onRecord)
            }
        }
        items(links, key = { it.momentId }) { link ->
            val moment = byId[link.momentId]
            if (moment != null) Card(onClick = onPlay, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Момент ${link.position + 1} · ${moment.durationMillis / 1000.0} сек")
                    Text(link.series, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onSeries(link.momentId, nextSeries(link.series)) }) { Text("Серия +") }
                        TextButton(onClick = { onRemove(link.momentId) }) { Text("Убрать") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("❤️", "😂", "😮").forEach { emoji ->
                            val active = (reactions[link.momentId] ?: emptyList()).contains(emoji)
                            TextButton(onClick = { onReact(link.momentId, emoji) }) {
                                Text(if (active) "$emoji ✓" else emoji)
                            }
                        }
                        val momentReactionCounts = reactionCounts[link.momentId].orEmpty()
                        if (momentReactionCounts.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                momentReactionCounts.forEach { summary ->
                                    val customId = summary.customEmojiId
                                    val standardEmoji = when (summary.reaction) {
                                        "HEART" -> "❤️"
                                        "SMILE" -> "😂"
                                        "WOW" -> "😮"
                                        else -> null
                                    }
                                    if (customId != null) {
                                        customEmojiBitmaps[customId]?.let { bitmap ->
                                            Image(bitmap.asImageBitmap(), contentDescription = summary.shortcode,
                                                modifier = Modifier.size(16.dp))
                                        } ?: Text(":" + (summary.shortcode ?: "emoji") + ":",
                                            style = MaterialTheme.typography.labelSmall)
                                    } else if (standardEmoji != null) {
                                        Text(standardEmoji, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(summary.count.toString(), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (customEmojis.isNotEmpty() && !accessToken.isNullOrBlank() && apiClient != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                customEmojis.take(25).forEach { customEmoji ->
                                    val activeCustom = (reactions[link.momentId] ?: emptyList()).contains("CUSTOM:" + customEmoji.id)
                                    TextButton(onClick = {
                                        onReact(link.momentId, "CUSTOM:" + customEmoji.id)
                                    }) {
                                        customEmojiBitmaps[customEmoji.id]?.let { bitmap ->
                                            Image(bitmap.asImageBitmap(), contentDescription = customEmoji.shortcode,
                                                modifier = Modifier.size(24.dp))
                                        } ?: Text(":" + customEmoji.shortcode + ":")
                                        if (activeCustom) Text(" ✓")
                                    }
                                }
                            }
                        }
                        customEmojiError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        val isPinned = pinnedMomentIds.contains(link.momentId)
                        val remoteMomentId = moment.remoteMomentId
                        if (canPinMoments) TextButton(onClick = {
                            val nextPinned = !isPinned
                            if (!remoteRoomId.isNullOrBlank() && !accessToken.isNullOrBlank() && apiClient != null && !remoteMomentId.isNullOrBlank()) {
                                pinScope.launch {
                                    runCatching { apiClient.setRoomMomentPinned(accessToken, remoteRoomId, remoteMomentId, nextPinned) }
                                        .onSuccess {
                                            pinnedMomentIds = if (nextPinned) pinnedMomentIds + link.momentId else pinnedMomentIds - link.momentId
                                            onPin(link.momentId)
                                            pinError = null
                                        }
                                        .onFailure { pinError = it.message ?: "Не удалось изменить закрепление" }
                                }
                            } else if (!remoteRoomId.isNullOrBlank() && !accessToken.isNullOrBlank() && apiClient != null) {
                                pinError = "Момент ещё не синхронизирован с сервером"
                            } else {
                                pinnedMomentIds = if (nextPinned) pinnedMomentIds + link.momentId else pinnedMomentIds - link.momentId
                                onPin(link.momentId)
                            }
                        }) {
                            Text(if (isPinned) "📌 ✓" else "📌")
                        }
                        TextButton(onClick = { onCapsule(link.momentId) }) { Text("⏳") }
                    }
                    (comments[link.momentId] ?: emptyList()).forEach { comment ->
                        Text("💬 $comment", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var commentInput by androidx.compose.runtime.saveable.rememberSaveable(link.momentId) { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        OutlinedTextField(value = commentInput, onValueChange = { commentInput = it.take(500) },
                            modifier = Modifier.weight(1f), placeholder = { Text("Комментарий…") }, singleLine = true)
                        TextButton(onClick = { if (commentInput.isNotBlank()) { onComment(link.momentId, commentInput); commentInput = "" } }) { Text("Отправить") }
                        TextButton(onClick = { onComplaint(link.momentId) }) { Text("⚠︎") }
                    }
                }
            }
        }
        item(key = "room-cloud") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!remoteRoomId.isNullOrBlank() && apiClient != null) {
                    MomentoSectionTitle("Общая шкала комнаты")
                    Text("Моменты всех участников, загруженные на сервер.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        OutlinedButton(onClick = { loadRemoteTimeline(reset = true) }, enabled = !remoteLoading && downloadingRemoteId == null) {
                            Text(if (remoteLoading) "Загрузка…" else "Обновить")
                        }
                        if (remoteCursor != null) {
                            TextButton(onClick = { loadRemoteTimeline(reset = false) }, enabled = !remoteLoading && downloadingRemoteId == null) { Text("Ещё моменты") }
                        }
                    }
                    remoteError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    val localRemoteIds = remember(links, byId) { links.mapNotNull { link -> byId[link.momentId]?.remoteMomentId }.toSet() }
                    val remoteOnlyMoments = remoteTimeline.filterNot { it.id in localRemoteIds }
                    if (remoteOnlyMoments.isEmpty() && !remoteLoading && remoteError == null) {
                        Text("Новых серверных моментов пока нет.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    remoteOnlyMoments.forEach { remote ->
                        val cached = remoteCache?.video(remote.id)?.let { it.isFile && it.length() > 0L } == true
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(remote.authorDisplayName, style = MaterialTheme.typography.titleSmall)
                                Text("${remote.durationMs / 1000.0} сек · ${remote.capturedAt}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                remote.caption?.takeIf { it.isNotBlank() }?.let { Text(it) }
                                OutlinedButton(
                                    onClick = { openRemoteMoment(remote) },
                                    enabled = !remoteLoading && downloadingRemoteId == null
                                ) {
                                    Text(if (downloadingRemoteId == remote.id) "Загрузка…" else if (cached) "Смотреть из кеша" else "Скачать и смотреть")
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "room-tools") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onInvite) { Text("Пригласить по ссылке") }
                }
                if (!remoteRoomId.isNullOrBlank() && !accessToken.isNullOrBlank() && apiClient != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showRoles = true }) { Text("Роли и права") }
                        OutlinedButton(onClick = { showFilm = true }) { Text("Общий фильм") }
                        OutlinedButton(onClick = { showPins = true }) { Text("Закрепления") }
                    }
                }
                MomentoInviteCard(room.name, onShare = ::shareRoomInvite)
                inviteShareError?.let { error ->
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                MomentoExchangeCard(onAnswer = { question, answer ->
                    chatInput = listOf(chatInput, question, answer).filter { it.isNotBlank() }.joinToString("\n")
                }, draftLength = chatInput.length)
                if (capsules.isNotEmpty()) {
                    Text("Капсулы времени", style = MaterialTheme.typography.titleMedium)
                    capsules.forEach { (id, momentId, openAt) ->
                        val opened = System.currentTimeMillis() >= openAt
                        Text(if (opened) "🔓 Капсула готова к вскрытию" else "🔒 Вскрытие: ${java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale("ru")).format(java.util.Date(openAt))}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Чат комнаты", style = MaterialTheme.typography.titleMedium)
                LazyColumn(Modifier.fillMaxWidth().height(160.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(chat) { (text, _) ->
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    OutlinedTextField(value = chatInput, onValueChange = { chatInput = it.take(500) },
                        modifier = Modifier.weight(1f), placeholder = { Text("Сообщение…") }, singleLine = true)
                    Button(onClick = { if (chatInput.isNotBlank()) { onSendChat(chatInput); chatInput = "" } }) { Text("Отправить") }
                }
            }
        }
        item(key = "room-back") { TextButton(onClick = onBack) { Text("Назад к комнатам") } }
    }
}

private fun nextSeries(series: String): String {
    val current = Regex("^День (\\d+)$").matchEntire(series)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return "День ${current + 1}"
}

/** One player per room; clips are chronological, never auto-played simultaneously. */
@Composable
fun RoomVlogPlayer(room: LocalSpace, moments: List<LocalMoment>, onBack: () -> Unit) {
    val context = LocalContext.current
    val ordered = remember(moments) { moments.sortedWith(compareBy<LocalMoment> { it.capturedAtMillis }.thenBy { it.id }) }
    var index by remember(room.id) { mutableIntStateOf(0) }
    var playing by remember(room.id) { mutableStateOf(true) }
    var muted by remember(room.id) { mutableStateOf(true) }
    var error by remember(room.id) { mutableStateOf<String?>(null) }
    val latestIndex = rememberUpdatedState(index)
    val latestLastIndex = rememberUpdatedState(ordered.lastIndex)
    LaunchedEffect(ordered.size) {
        index = index.coerceIn(0, (ordered.lastIndex).coerceAtLeast(0))
    }
    val player = remember(context, room.id) { ExoPlayer.Builder(context).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).build() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { playing = false; player.pause() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (latestIndex.value < latestLastIndex.value) index = latestIndex.value + 1
                    else playing = false
                }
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
        error = null
        if (moment == null) player.clearMediaItems()
        else {
            val file = java.io.File(moment.localPath)
            if (!kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { file.isFile }) { error = "Видео отсутствует на устройстве"; player.clearMediaItems() }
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
        JournalHeading("Просмотр", room.name)
        Text("Момент ${if (ordered.isEmpty()) 0 else index + 1} из ${ordered.size}")
        if (ordered.isEmpty()) Text("В комнате пока нет доступных видео") else {
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; this.player = player } },
                update = { it.player = player },
                modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(index, ordered.size) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { if (index > 0) index-- }, enabled = index > 0) { Text("Назад") }
                Button(onClick = { playing = !playing }) { Text(if (playing) "Пауза" else "Играть") }
                OutlinedButton(onClick = { muted = !muted }) { Text(if (muted) "Звук вкл." else "Без звука") }
                OutlinedButton(onClick = { if (index < ordered.lastIndex) index++ }, enabled = index < ordered.lastIndex) { Text("Далее") }
            }
        }
        TextButton(onClick = onBack) { Text("Закрыть просмотр") }
    }
}


@Composable
private fun RemoteMomentPlayerDialog(
    roomName: String,
    moment: RemoteMoment,
    file: java.io.File,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(file.absolutePath) { ExoPlayer.Builder(context).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).build() }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(player, file.absolutePath) {
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.prepare()
        player.playWhenReady = true
    }
    AlertDialog(
        icon = { JournalDialogLabel("Воспроизведение", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismiss,
        title = { Text(roomName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(moment.authorDisplayName, style = MaterialTheme.typography.titleSmall)
                AndroidView(
                    factory = { PlayerView(it).apply { useController = true; this.player = player } },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxWidth().height(300.dp)
                )
                moment.caption?.takeIf { it.isNotBlank() }?.let { Text(it) }
                Text("${moment.durationMs / 1000.0} сек · ${moment.capturedAt}",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
}
