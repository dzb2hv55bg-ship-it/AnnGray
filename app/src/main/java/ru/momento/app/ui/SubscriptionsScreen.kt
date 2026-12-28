package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.DisposableEffect
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.awaitCancellation
import ru.momento.app.network.MomentoApiException
import java.io.File
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import org.json.JSONObject
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteSpace
import ru.momento.app.network.RemoteMoment

private data class FollowedRoom(val id: String, val name: String, val author: String, val notify: Boolean)
private data class FollowedAuthor(val id: String, val name: String, val notify: Boolean)
private data class FollowedUpdate(val spaceId: String, val roomName: String, val momentId: String)
private data class FriendSearchResult(val id: String, val name: String, val relationship: String, val requestId: String?)
private data class FriendRequestItem(val id: String, val userId: String, val name: String)
private data class BlockedUserItem(val id: String, val name: String)

@Composable
fun SubscriptionsScreen(accessToken: String, api: MomentoApiClient, onOpenRoom: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var followed by remember { mutableStateOf<List<FollowedRoom>>(emptyList()) }
    var followedAuthors by remember { mutableStateOf<List<FollowedAuthor>>(emptyList()) }
    var pendingAuthor by remember { mutableStateOf<String?>(null) }
    var updates by remember { mutableStateOf<List<FollowedUpdate>>(emptyList()) }
    var discovered by remember { mutableStateOf<List<RemoteSpace>>(emptyList()) }
    var discoveredAuthors by remember { mutableStateOf<List<ru.momento.app.network.RemoteAuthor>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selectedInterest by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var pendingRoom by remember { mutableStateOf<String?>(null) }
    var pendingFriend by remember { mutableStateOf<String?>(null) }
    var friends by remember { mutableStateOf<List<FriendRequestItem>>(emptyList()) }
    var incomingFriendRequests by remember { mutableStateOf<List<FriendRequestItem>>(emptyList()) }
    var outgoingFriendRequests by remember { mutableStateOf<List<FriendRequestItem>>(emptyList()) }
    var peopleResults by remember { mutableStateOf<List<FriendSearchResult>>(emptyList()) }
    var selectedProfileId by remember { mutableStateOf<String?>(null) }
    var selectedProfile by remember { mutableStateOf<JSONObject?>(null) }
    var profileLoading by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }
    var profileActionMessage by remember { mutableStateOf<String?>(null) }
    var blockedUsers by remember { mutableStateOf<List<BlockedUserItem>>(emptyList()) }
    var blockConfirmId by remember { mutableStateOf<String?>(null) }
    var reportTargetId by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("OTHER") }
    var safetyActionBusy by remember { mutableStateOf(false) }
    LaunchedEffect(accessToken, refreshKey) {
        loading = true
        error = null
        try {
            val query = search.trim()
            val (subscriptions, news) = coroutineScope {
                val feed = async { api.getSubscriptionUpdates(accessToken).optJSONArray("items") }
                api.getSubscriptions(accessToken) to feed.await()
            }
            val roomArray = subscriptions.optJSONArray("rooms")
            followed = (0 until (roomArray?.length() ?: 0)).map { i ->
                val item = roomArray!!.getJSONObject(i)
                FollowedRoom(item.getString("id"), item.getString("name"), item.optString("author_name"), item.optBoolean("notify", true))
            }
            val authorArray = subscriptions.optJSONArray("authors")
            followedAuthors = (0 until (authorArray?.length() ?: 0)).map { i ->
                val item = authorArray!!.getJSONObject(i)
                FollowedAuthor(item.getString("id"), item.optString("display_name").ifBlank { "Автор MOMENTO" }, item.optBoolean("notify", true))
            }
            updates = (0 until (news?.length() ?: 0)).map { i ->
                val item = news!!.getJSONObject(i)
                FollowedUpdate(item.getString("space_id"), item.getString("room_name"), item.getString("moment_id"))
            }
            coroutineScope {
                val authors = async { api.discoverAuthors(accessToken, query) }
                discovered = api.discoverSpaces(accessToken, query)
                discoveredAuthors = authors.await()
            }
            val blocked = api.getBlockedUsers(accessToken).optJSONArray("items")
            blockedUsers = (0 until (blocked?.length() ?: 0)).map { index ->
                val item = blocked!!.getJSONObject(index)
                BlockedUserItem(item.getString("id"), item.optString("display_name").ifBlank { "Пользователь MOMENTO" })
            }
            val graph = api.getFriendGraph(accessToken)
            fun parseFriendItems(key: String, requestItems: Boolean): List<FriendRequestItem> {
                val array = graph.optJSONArray(key) ?: return emptyList()
                return (0 until array.length()).map { index ->
                    val item = array.getJSONObject(index)
                    FriendRequestItem(
                        id = if (requestItems) item.getString("id") else item.getString("id"),
                        userId = if (requestItems) item.getString("user_id") else item.getString("id"),
                        name = item.optString("display_name").ifBlank { "Пользователь MOMENTO" }
                    )
                }
            }
            friends = parseFriendItems("friends", false)
            incomingFriendRequests = parseFriendItems("incoming", true)
            outgoingFriendRequests = parseFriendItems("outgoing", true)
            val people = api.searchPeople(accessToken, query).optJSONArray("items")
            peopleResults = (0 until (people?.length() ?: 0)).map { index ->
                val item = people!!.getJSONObject(index)
                FriendSearchResult(
                    id = item.getString("id"),
                    name = item.optString("display_name").ifBlank { "Пользователь MOMENTO" },
                    relationship = item.optString("relationship", "NONE"),
                    requestId = if (item.isNull("request_id")) null else item.optString("request_id")
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            error = exception.message ?: "Не удалось подключиться к серверу"
        } finally { loading = false }
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(horizontal = MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "subscription-search") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalHeading("Лента", "Подписки", "Обновления комнат и авторов")
                OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Найти комнаты и авторов") }, singleLine = true)
                MomentoInterestChips(selectedInterest, { selectedInterest = it; if (it != null) search = it else if (search in momentoInterests) search = "" })
                TextButton(onClick = { refreshKey++ }) { Text("Найти / обновить") }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { message ->
                    MomentoStatePanel("Не удалось загрузить подписки", message, "Повторить", { refreshKey++ }, isError = true)
                }
            }
        }
        if (!loading && error == null) {
            item { Text("Мои комнаты в подписках", style = MaterialTheme.typography.titleMedium) }
            if (followed.isEmpty()) item { MomentoEmptyState(emoji = "🫶", title = "Пока нет подписок",
                message = "Подпишись на интересные комнаты, чтобы видеть новые моменты здесь.") }
            items(followed, key = { "follow_${it.id}" }) { room ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(room.name, style = MaterialTheme.typography.titleMedium)
                        Text(room.author)
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Switch(
                                checked = room.notify,
                                enabled = pendingRoom != room.id,
                                onCheckedChange = { enabled ->
                                    pendingRoom = room.id
                                    scope.launch {
                                        try { api.setRoomNotifications(accessToken, room.id, enabled); refreshKey++ }
                                        catch (e: Exception) { error = e.message ?: "Не удалось изменить уведомления" }
                                        finally { pendingRoom = null }
                                    }
                                }
                            )
                            Text("Уведомления")
                        }
                        Row {
                            TextButton(onClick = { onOpenRoom(room.id) }) { Text("Смотреть") }
                            TextButton(enabled = pendingRoom != room.id, onClick = {
                                pendingRoom = room.id
                                scope.launch {
                                    try { api.setRoomFollow(accessToken, room.id, false); refreshKey++ }
                                    catch (e: Exception) { error = e.message ?: "Ошибка отписки" }
                                    finally { pendingRoom = null }
                                }
                            }) { Text("Отписаться") }
                        }
                    }
                }
            }
            item { Text("Авторы, на которых я подписан", style = MaterialTheme.typography.titleMedium) }
            if (followedAuthors.isEmpty()) item { MomentoEmptyState(emoji = "👤", title = "Нет подписок на авторов",
                message = "Подписки на авторов будут отображаться здесь вместе с комнатами.") }
            items(followedAuthors, key = { "author_${it.id}" }) { author ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(author.name, style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Switch(
                                    checked = author.notify,
                                    enabled = pendingAuthor != author.id,
                                    onCheckedChange = { enabled ->
                                        pendingAuthor = author.id
                                        scope.launch {
                                            try { api.setAuthorNotifications(accessToken, author.id, enabled); refreshKey++ }
                                            catch (e: Exception) { error = e.message ?: "Не удалось изменить уведомления автора" }
                                            finally { pendingAuthor = null }
                                        }
                                    }
                                )
                                Text("Уведомления")
                            }
                        }
                        TextButton(enabled = pendingAuthor != author.id, onClick = {
                            pendingAuthor = author.id
                            scope.launch {
                                try { api.setAuthorFollow(accessToken, author.id, false); refreshKey++ }
                                catch (e: Exception) { error = e.message ?: "Ошибка отписки от автора" }
                                finally { pendingAuthor = null }
                            }
                        }) { Text("Отписаться") }
                    }
                }
            }
            item { Text("Новые моменты", style = MaterialTheme.typography.titleMedium) }
            if (updates.isEmpty()) item { MomentoEmptyState(emoji = "⏳", title = "Нет новых моментов",
                message = "Когда авторы опубликуют видео, они появятся здесь.") }
            items(updates, key = { "update_${it.momentId}" }) { update ->
                TextButton(onClick = { onOpenRoom(update.spaceId) }) { Text("${update.roomName} — новый момент") }
            }
            item { Text("Друзья", style = MaterialTheme.typography.titleMedium) }
            if (friends.isEmpty()) item {
                Text("Пока нет друзей. Найди человека по имени и отправь запрос.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(friends, key = { "friend_${it.userId}" }) { friend ->
                TextButton(onClick = { selectedProfileId = friend.userId }) { Text(friend.name) }
            }
            item { Text("Заблокированные пользователи", style = MaterialTheme.typography.titleMedium) }
            if (blockedUsers.isEmpty()) item {
                Text("Список блокировок пуст", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(blockedUsers, key = { "blocked_${it.id}" }) { blocked ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(blocked.name, modifier = Modifier.weight(1f))
                    TextButton(enabled = !safetyActionBusy, onClick = {
                        safetyActionBusy = true
                        scope.launch {
                            try { api.unblockUser(accessToken, blocked.id); refreshKey++ }
                            catch (failure: Exception) { error = failure.message ?: "Не удалось снять блокировку" }
                            finally { safetyActionBusy = false }
                        }
                    }) { Text("Разблокировать") }
                }
            }
            item { Text("Входящие запросы в друзья", style = MaterialTheme.typography.titleMedium) }
            if (incomingFriendRequests.isEmpty()) item {
                Text("Новых запросов нет", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(incomingFriendRequests, key = { "friend_in_${it.id}" }) { request ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(request.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        TextButton(enabled = pendingFriend != request.id, onClick = {
                            pendingFriend = request.id
                            scope.launch {
                                try { api.respondFriendRequest(accessToken, request.id, true); refreshKey++ }
                                catch (e: Exception) { error = e.message ?: "Не удалось принять запрос" }
                                finally { pendingFriend = null }
                            }
                        }) { Text("Принять") }
                        TextButton(enabled = pendingFriend != request.id, onClick = {
                            pendingFriend = request.id
                            scope.launch {
                                try { api.respondFriendRequest(accessToken, request.id, false); refreshKey++ }
                                catch (e: Exception) { error = e.message ?: "Не удалось отклонить запрос" }
                                finally { pendingFriend = null }
                            }
                        }) { Text("Отклонить") }
                    }
                }
            }
            item { Text("Отправленные запросы", style = MaterialTheme.typography.titleMedium) }
            items(outgoingFriendRequests, key = { "friend_out_${it.id}" }) { request ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(request.name, modifier = Modifier.weight(1f))
                    TextButton(enabled = pendingFriend != request.id, onClick = {
                        pendingFriend = request.id
                        scope.launch {
                            try { api.cancelFriendRequest(accessToken, request.id); refreshKey++ }
                            catch (e: Exception) { error = e.message ?: "Не удалось отменить запрос" }
                            finally { pendingFriend = null }
                        }
                    }) { Text("Отменить") }
                }
            }
            item { Text("Поиск людей", style = MaterialTheme.typography.titleMedium) }
            items(peopleResults, key = { "person_${it.id}" }) { person ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            TextButton(onClick = { selectedProfileId = person.id }) { Text(person.name, style = MaterialTheme.typography.titleSmall) }
                            Text(when (person.relationship) {
                                "FRIENDS" -> "Уже в друзьях"
                                "REQUEST_SENT" -> "Запрос отправлен"
                                "REQUEST_RECEIVED" -> "Этот человек отправил тебе запрос"
                                else -> "Пользователь MOMENTO"
                            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        when (person.relationship) {
                            "FRIENDS" -> Unit
                            "REQUEST_RECEIVED" -> TextButton(enabled = pendingFriend != person.id, onClick = {
                                val requestId = person.requestId ?: return@TextButton
                                pendingFriend = person.id
                                scope.launch {
                                    try { api.respondFriendRequest(accessToken, requestId, true); refreshKey++ }
                                    catch (e: Exception) { error = e.message ?: "Не удалось принять запрос" }
                                    finally { pendingFriend = null }
                                }
                            }) { Text("Принять") }
                            "REQUEST_SENT" -> TextButton(enabled = pendingFriend != person.id, onClick = {
                                val requestId = person.requestId ?: return@TextButton
                                pendingFriend = person.id
                                scope.launch {
                                    try { api.cancelFriendRequest(accessToken, requestId); refreshKey++ }
                                    catch (e: Exception) { error = e.message ?: "Не удалось отменить запрос" }
                                    finally { pendingFriend = null }
                                }
                            }) { Text("Отменить") }
                            else -> Button(enabled = pendingFriend != person.id, onClick = {
                                pendingFriend = person.id
                                scope.launch {
                                    try { api.sendFriendRequest(accessToken, person.id); refreshKey++ }
                                    catch (e: Exception) { error = e.message ?: "Не удалось отправить запрос" }
                                    finally { pendingFriend = null }
                                }
                            }) { Text("В друзья") }
                        }
                    }
                }
            }
            item { Text("Авторы для подписки", style = MaterialTheme.typography.titleMedium) }
            items(discoveredAuthors, key = { "discover_author_${it.id}" }) { author ->
                if (followedAuthors.none { it.id == author.id }) {
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(author.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("${author.publicRoomCount} открытых комнат", style = MaterialTheme.typography.bodySmall)
                            }
                            Button(enabled = pendingAuthor != author.id, onClick = {
                                pendingAuthor = author.id
                                scope.launch {
                                    try { api.setAuthorFollow(accessToken, author.id, true); refreshKey++ }
                                    catch (e: Exception) { error = e.message ?: "Ошибка подписки на автора" }
                                    finally { pendingAuthor = null }
                                }
                            }) { Text("Подписаться") }
                        }
                    }
                }
            }
            item { Text("Открытые комнаты", style = MaterialTheme.typography.titleMedium) }
            items(discovered, key = { "discovery_${it.id}" }) { room ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(room.name, style = MaterialTheme.typography.titleMedium)
                        Text(room.description)
                        Row {
                            TextButton(onClick = { onOpenRoom(room.id) }) { Text("Открыть") }
                            if (followed.none { it.id == room.id }) {
                                Button(enabled = pendingRoom != room.id, onClick = {
                                    pendingRoom = room.id
                                    scope.launch {
                                        try { api.setRoomFollow(accessToken, room.id, true); refreshKey++ }
                                        catch (e: Exception) { error = e.message ?: "Ошибка подписки" }
                                        finally { pendingRoom = null }
                                    }
                                }) { Text("Подписаться") }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(selectedProfileId, accessToken) {
        val targetId = selectedProfileId ?: return@LaunchedEffect
        profileLoading = true
        profileError = null
        selectedProfile = null
        try {
            selectedProfile = api.getUserProfile(accessToken, targetId)
        } catch (failure: Exception) {
            profileError = failure.message ?: "Не удалось открыть профиль"
        } finally { profileLoading = false }
    }
    if (selectedProfileId != null) {
        val profile = selectedProfile
        AlertDialog(
            icon = { JournalDialogLabel("Автор", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { selectedProfileId = null; selectedProfile = null; profileError = null },
            title = { Text(profile?.optString("displayName").orEmpty().ifBlank { "Профиль MOMENTO" }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (profileLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    profileError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    profile?.let {
                        val bio = it.optString("bio")
                        if (bio.isNotBlank()) Text(bio)
                        val stats = it.optJSONObject("stats")
                        if (stats != null) {
                            Text("Моменты: ${stats.optInt("moments")}")
                            Text("Комнаты: ${stats.optInt("rooms")}")
                            Text("Подписчики: ${stats.optInt("subscribers")}")
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = !safetyActionBusy, onClick = {
                        reportTargetId = selectedProfileId
                        reportReason = "OTHER"
                    }) { Text("Пожаловаться") }
                    TextButton(enabled = !safetyActionBusy, onClick = { blockConfirmId = selectedProfileId }) { Text("Заблокировать") }
                    TextButton(onClick = { selectedProfileId = null; selectedProfile = null; profileError = null }) { Text("Закрыть") }
                }
            }
        )
    }
    blockConfirmId?.let { targetId ->
        AlertDialog(
            icon = { JournalDialogLabel("Безопасность", true) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.error,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { if (!safetyActionBusy) blockConfirmId = null },
            title = { Text("Заблокировать пользователя?") },
            text = { Text("Пользователь не сможет взаимодействовать с тобой в MOMENTO. Его публичный профиль и контент будут скрыты.") },
            confirmButton = {
                TextButton(enabled = !safetyActionBusy, onClick = {
                    safetyActionBusy = true
                    scope.launch {
                        try {
                            api.blockUser(accessToken, targetId)
                            blockConfirmId = null
                            selectedProfileId = null
                            selectedProfile = null
                            refreshKey++
                        } catch (failure: Exception) {
                            profileError = failure.message ?: "Не удалось заблокировать пользователя"
                        } finally { safetyActionBusy = false }
                    }
                }) { Text(if (safetyActionBusy) "…" else "Заблокировать") }
            },
            dismissButton = { TextButton(enabled = !safetyActionBusy, onClick = { blockConfirmId = null }) { Text("Отмена") } }
        )
    }
    reportTargetId?.let { targetId ->
        val reasons = listOf(
            "SPAM" to "Спам",
            "HARASSMENT" to "Оскорбления и травля",
            "INAPPROPRIATE" to "Неприемлемый контент",
            "CHILD_SAFETY" to "Безопасность ребёнка",
            "IMPERSONATION" to "Выдаёт себя за другого",
            "OTHER" to "Другое"
        )
        AlertDialog(
            icon = { JournalDialogLabel("Модерация", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { if (!safetyActionBusy) reportTargetId = null },
            title = { Text("Причина жалобы") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    reasons.forEach { (key, label) ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = reportReason == key, onClick = { reportReason = key }, enabled = !safetyActionBusy)
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !safetyActionBusy, onClick = {
                    safetyActionBusy = true
                    scope.launch {
                        try {
                            api.reportSafetyIssue(accessToken, "targetUserId", targetId, reportReason)
                            reportTargetId = null
                            profileActionMessage = "Жалоба отправлена. Спасибо, что помогаешь поддерживать безопасность MOMENTO."
                        } catch (failure: Exception) {
                            profileError = failure.message ?: "Не удалось отправить жалобу"
                        } finally { safetyActionBusy = false }
                    }
                }) { Text(if (safetyActionBusy) "Отправляю…" else "Отправить") }
            },
            dismissButton = { TextButton(enabled = !safetyActionBusy, onClick = { reportTargetId = null }) { Text("Отмена") } }
        )
    }
    profileActionMessage?.let { message ->
        AlertDialog(
            icon = { JournalDialogLabel("Профиль", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { profileActionMessage = null }, title = { Text("MOMENTO") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { profileActionMessage = null }) { Text("Хорошо") } })
    }
}

@Composable
fun PublicRoomScreen(accessToken: String, roomId: String, api: MomentoApiClient, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reportTargetType by remember(roomId) { mutableStateOf<String?>(null) }
    var reportTargetId by remember(roomId) { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("OTHER") }
    var reportBusy by remember { mutableStateOf(false) }
    var reportMessage by remember { mutableStateOf<String?>(null) }
    var reportFailed by remember { mutableStateOf(false) }
    var moments by remember(roomId) { mutableStateOf<List<RemoteMoment>>(emptyList()) }
    var error by remember(roomId) { mutableStateOf<String?>(null) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var retry by remember(roomId) { mutableIntStateOf(0) }
    var currentIndex by remember(roomId) { mutableIntStateOf(0) }
    val context = LocalContext.current
    var cachedVideo by remember(roomId, accessToken) { mutableStateOf<File?>(null) }
    var paused by remember(roomId) { mutableStateOf(false) }
    var muted by remember(roomId) { mutableStateOf(false) }
    var videoRetry by remember(roomId) { mutableIntStateOf(0) }
    var videoError by remember(roomId) { mutableStateOf<String?>(null) }
    var videoProgress by remember(roomId) { mutableIntStateOf(0) }
    val player = remember(context, roomId) { ExoPlayer.Builder(context).setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true).build() }
    // The player listener outlives individual recompositions; read the latest timeline state.
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestLastIndex by rememberUpdatedState(moments.lastIndex)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { paused = true; player.pause() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && latestCurrentIndex < latestLastIndex) currentIndex = latestCurrentIndex + 1
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                videoError = "Ошибка воспроизведения"
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(paused, muted, player) {
        player.playWhenReady = !paused
        player.volume = if (muted) 0f else 1f
    }

    LaunchedEffect(roomId, currentIndex, moments, accessToken, videoRetry) {
        player.stop(); player.clearMediaItems()
        cachedVideo = null
        videoError = null
        videoProgress = 0
        val selected = moments.getOrNull(currentIndex) ?: return@LaunchedEffect
        // A unique short-lived path per playback. Always reauthorize before use.
        val file = File(context.cacheDir, "momento_${java.util.UUID.randomUUID()}.mp4")
        try {
            videoProgress = 0
            cachedVideo = api.downloadMomentVideo(accessToken, selected.id, file) { percent -> videoProgress = percent }
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            player.prepare()
            player.playWhenReady = !paused && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
            awaitCancellation()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            videoError = if (e is MomentoApiException && e.statusCode == 401) "Сессия истекла. Войди снова"
                else e.message ?: "Не удалось получить видео"
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                file.delete()
            }
        }
    }
    LaunchedEffect(roomId, retry) {
        loading = true
        error = null
        try { moments = api.getSpaceTimeline(accessToken, roomId).items.reversed() }
        catch (e: Exception) { error = e.message ?: "Ошибка загрузки комнаты" }
        finally { loading = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text(if (accessToken.isBlank()) "Назад к комнатам" else "Назад к подпискам") }
        JournalHeading("Подписки", "Моменты комнаты")
        TextButton(onClick = { reportTargetType = "targetSpaceId"; reportTargetId = roomId }) { Text("Пожаловаться на комнату") }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { MomentoStatePanel("Не удалось получить влог", it, "Повторить", { retry++ }, isError = true) }
        if (!loading && error == null) {
            if (moments.isEmpty()) MomentoStatePanel("Пока нет моментов", "В этой комнате ещё нет доступных записей.")
            else {
                val selected = moments[currentIndex.coerceIn(moments.indices)]
                Text("Момент ${currentIndex + 1} из ${moments.size}")
                Text("${selected.capturedAt} · ${selected.authorDisplayName}")
                TextButton(onClick = { reportTargetType = "targetMomentId"; reportTargetId = selected.id }) { Text("Пожаловаться на момент") }
                videoError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val file = cachedVideo
                if (file != null) {
                    AndroidView(factory = { ctx -> PlayerView(ctx).apply {
                        useController = false
                        this.player = player
                    } }, update = { it.player = player },
                        modifier = Modifier.fillMaxWidth().height(380.dp).pointerInput(currentIndex) {
                            var drag = 0f
                            detectHorizontalDragGestures(onHorizontalDrag = { _, dx -> drag += dx }, onDragEnd = {
                                if (drag < -48.dp.toPx() && currentIndex < moments.lastIndex) currentIndex++
                                if (drag > 48.dp.toPx() && currentIndex > 0) currentIndex--
                                drag = 0f
                            })
                        })
                } else if (videoError == null) {
                    if (videoProgress > 0) {
                        Column {
                            LinearProgressIndicator(
                                progress = { videoProgress / 100f },
                                modifier = Modifier.fillMaxWidth())
                            Text("Загрузка видео… $videoProgress%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else CircularProgressIndicator()
                }
                if (videoError != null) TextButton(onClick = { videoRetry++ }) { Text("Повторить загрузку") }
                FlowRow {
                    TextButton(onClick = { paused = !paused }) { Text(if (paused) "Играть" else "Пауза") }
                    TextButton(onClick = { muted = !muted }) { Text(if (muted) "Включить звук" else "Без звука") }
                    TextButton(enabled = currentIndex > 0, onClick = { currentIndex-- }) { Text("Назад") }
                    TextButton(enabled = currentIndex < moments.lastIndex, onClick = { currentIndex++ }) { Text("Следующий") }
                }
            }
        }
    }
    reportMessage?.let { message ->
        AlertDialog(
            icon = { JournalDialogLabel("Обращение", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { reportMessage = null }, title = { Text(if (reportFailed) "Не удалось отправить жалобу" else "Жалоба отправлена") },
            text = { Text(message) }, confirmButton = { TextButton(onClick = { reportMessage = null; reportFailed = false }) { Text("Хорошо") } })
    }
    val targetType = reportTargetType
    val targetId = reportTargetId
    if (targetType != null && targetId != null) {
        val reasons = listOf(
            "SPAM" to "Спам",
            "HARASSMENT" to "Оскорбления и травля",
            "INAPPROPRIATE" to "Неприемлемый контент",
            "CHILD_SAFETY" to "Безопасность ребёнка",
            "IMPERSONATION" to "Выдаёт себя за другого",
            "OTHER" to "Другое"
        )
        AlertDialog(
            icon = { JournalDialogLabel("Модерация", false) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { if (!reportBusy) { reportTargetType = null; reportTargetId = null } },
            title = { Text("Причина жалобы") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    reasons.forEach { (key, label) ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(selected = reportReason == key, onClick = { reportReason = key }, enabled = !reportBusy)
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !reportBusy, onClick = {
                    reportBusy = true
                    scope.launch {
                        try {
                            api.reportSafetyIssue(accessToken, targetType, targetId, reportReason)
                            reportTargetType = null
                            reportTargetId = null
                            reportFailed = false
                            reportMessage = "Жалоба передана команде модерации MOMENTO."
                        } catch (failure: Exception) {
                            reportFailed = true
                            reportMessage = failure.message ?: "Не удалось отправить жалобу"
                            reportTargetType = null
                            reportTargetId = null
                        } finally { reportBusy = false }
                    }
                }) { Text(if (reportBusy) "Отправляю…" else "Отправить") }
            },
            dismissButton = { TextButton(enabled = !reportBusy, onClick = { reportTargetType = null; reportTargetId = null }) { Text("Отмена") } }
        )
    }
}
