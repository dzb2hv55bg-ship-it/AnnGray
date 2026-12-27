package ru.momento.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import com.vk.id.VKID
import com.vk.id.logout.VKIDLogoutCallback
import com.vk.id.logout.VKIDLogoutFail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ru.momento.app.data.LocalMoment
import ru.momento.app.data.LocalMomentDatabase
import ru.momento.app.data.LocalSpace
import ru.momento.app.data.LocalSpaceDatabase
import ru.momento.app.network.MomentoSessionVault
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.MomentoAuthClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Tab(val label: String) {
    SPACES("Комнаты"), SUBSCRIPTIONS("Подписки"), CREATE("Создать"), MINE("Мои комнаты"), SEARCH("Поиск"), PROFILE("Профиль"), ARCHIVE("Архив"), CALENDAR("Календарь"), CAPSULES("Капсулы"), RECORD("Момент"), ROOM_DETAIL("Комната"), ROOM_PLAYER("Просмотр"), TIPS("Советы"), CHANGELOG("Обновления"), PLANS("Тарифы"), MODERATION("Модерация")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentoApp(dark: Boolean = true, toggleTheme: () -> Unit = {}) {
    val launchActivity = LocalContext.current as? android.app.Activity
    val initialRoom = launchActivity?.intent?.getStringExtra("record_room_id")
        ?: launchActivity?.intent?.getStringExtra("deep_link")?.removePrefix("momento://room/")?.takeIf { it.matches(Regex("[0-9a-fA-F-]{36}")) }
    val initialInviteToken = launchActivity?.intent?.data
        ?.takeIf { it.scheme == "momento" && it.host == "invite" }?.lastPathSegment
    var pendingInviteToken by rememberSaveable {
        mutableStateOf(initialInviteToken?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{40,64}")) })
    }
    var selectedTab by rememberSaveable { mutableStateOf(Tab.SPACES) }
    var archiveError by rememberSaveable { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) archiveError = "Уведомления отключены. Разреши их в настройках Android."
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exactAlarmSettingsLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) {
        ru.momento.app.data.RoomAlarmScheduler.rescheduleAll(context)
        archiveError = if (ru.momento.app.data.RoomAlarmScheduler.canUseExactAlarms(context))
            "Точные напоминания разрешены" else "Уведомления могут приходить с задержкой"
    }
    val sessionVault = remember(context) { MomentoSessionVault(context) }
    var authSession by remember { mutableStateOf(sessionVault.read()) }
    var logoutBusy by remember { mutableStateOf(false) }
    val authClient = remember { MomentoAuthClient(ru.momento.app.BuildConfig.MOMENTO_API_BASE_URL) }
    LaunchedEffect(authSession?.refreshToken) {
        val initial = authSession ?: return@LaunchedEffect
        val expectedToken = initial.refreshToken
        while (authSession?.refreshToken == expectedToken) {
            val waitMillis = initial.expiresAtMillis - System.currentTimeMillis() - 60_000L
            if (waitMillis > 0L) delay(waitMillis)
            if (authSession?.refreshToken != expectedToken) break
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val owner = sessionVault.readVerifiedAccountId()
                    if (owner == null) null
                    else ru.momento.app.network.MomentoSessionRefresh.refreshForOwner(sessionVault, owner)
                }
            }
            val refreshed = result.getOrNull()
            if (refreshed != null) {
                // The worker may have refreshed this session first. Do not overwrite it.
                if (sessionVault.read()?.refreshToken == refreshed.refreshToken) authSession = refreshed
                break
            }
            val failure = result.exceptionOrNull()
            if (failure is ru.momento.app.network.MomentoApiException && failure.statusCode == 401) {
                // Never clear a newer session that replaced the rejected token.
                if (sessionVault.read()?.refreshToken == expectedToken) {
                    withContext(Dispatchers.IO) { sessionVault.clear() }
                    authSession = null
                }
                break
            }
            delay(15_000L)
        }
    }
    // Age gate (13+) and data-processing consent (ст. 10.1): shown once, before anything else.
    var ageConfirmed by rememberSaveable { mutableStateOf(ComplianceStore.isAgeConfirmed(context)) }
    var consentGiven by rememberSaveable { mutableStateOf(ComplianceStore.isDataConsentGiven(context)) }
    if (!ageConfirmed) {
        AgeGateScreen(
            onConfirmed = { ComplianceStore.confirmAge(context); ageConfirmed = true },
            onRefused = {}
        )
        return
    }
    if (!consentGiven) {
        ConsentScreen(
            onAccepted = { ComplianceStore.giveDataConsent(context); consentGiven = true },
            onDeclined = {}
        )
        return
    }
    var guestMode by rememberSaveable { mutableStateOf(false) }
    var guestRecording by rememberSaveable { mutableStateOf(false) }
    var guestArchive by rememberSaveable { mutableStateOf(false) }
    var guestPublishing by rememberSaveable { mutableStateOf(false) }
    var guestLoginOnly by rememberSaveable { mutableStateOf(false) }
    // Device-only local account: full offline access before a server exists.
    var localMode by rememberSaveable { mutableStateOf(false) }
    if (authSession == null && guestMode && !guestPublishing) {
        // Guest records into a device-only local account: full camera and archive access, no server.
        val guestAccountId = ru.momento.app.data.LocalAccountStore.ensure(context)
        val guestDatabase = remember(context, guestAccountId) { LocalMomentDatabase(context, guestAccountId) }
        var guestMoments by remember(guestAccountId) { mutableStateOf(emptyList<ru.momento.app.data.LocalMoment>()) }
        LaunchedEffect(guestDatabase) {
            guestMoments = withContext(Dispatchers.IO) { guestDatabase.recoverUnindexedCaptures(context); guestDatabase.getMoments() }
        }
        if (guestRecording) {
            CameraScreen(
                verifiedOwnerId = guestAccountId,
                roomNames = emptyList(),
                selectedRoomId = null,
                onSaved = { file, durationMillis ->
                    withContext(Dispatchers.IO) { guestDatabase.insertMoment(file, durationMillis) }
                    guestMoments = withContext(Dispatchers.IO) { guestDatabase.getMoments() }
                    guestRecording = false
                },
                onClose = { guestRecording = false }
            )
            return
        }
        if (guestArchive) {
            Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { guestArchive = false }) { Text("← Назад") }
                    MomentoSectionTitle("Гостевой архив", "Моменты хранятся только на этом устройстве")
                    if (guestMoments.isEmpty()) {
                        Text("Пока нет записей. Сними первый момент — он сохранится прямо здесь, без аккаунта.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(guestMoments, key = { it.id }) { moment ->
                                MomentoRoomTile(
                                    title = java.text.SimpleDateFormat("d MMMM, HH:mm", java.util.Locale("ru")).format(java.util.Date(moment.capturedAtMillis)),
                                    description = "Локальный момент · ${moment.durationMillis / 1000} с",
                                    metadata = "Сохранено на устройстве",
                                    onClick = { guestRecording = true }
                                )
                            }
                        }
                    }
                    MomentoPrimaryAction("Записать момент", onClick = { guestRecording = true })
                }
            }
            return
        }
        GuestHomeScreen(
            onPublish = { guestPublishing = true; guestLoginOnly = false },
            onSignIn = { guestPublishing = true; guestLoginOnly = true },
            onLeave = { guestMode = false },
            onRecord = { guestRecording = true }
        )
        return
    }
    if (authSession == null && !localMode) {
        if (guestPublishing) {
            androidx.compose.material3.TextButton(onClick = { guestPublishing = false }) {
                Text("Отмена — вернуться в гостевой режим")
            }
            if (!guestLoginOnly) Text("Чтобы записывать и публиковать моменты, сначала войди в аккаунт.", modifier = Modifier.padding(16.dp))
        }
        AuthScreen(vault = sessionVault,
            onAuthenticated = { authSession = it; if (guestPublishing && !guestLoginOnly) selectedTab = Tab.CREATE; guestPublishing = false; guestMode = false },
            onGuest = { guestMode = true; guestPublishing = false },
            onLocalAccount = { localMode = true; guestPublishing = false; guestMode = false })
        return
    }
    // Fail closed until /auth/me verifies which account owns the local archive.
    var verifiedAccountId by remember(authSession?.accessToken) { mutableStateOf(sessionVault.readVerifiedAccountId()) }
    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(authSession?.accessToken) {
        val token = authSession?.accessToken ?: return@LaunchedEffect
        // Hand the push token store a fresh access token so FCM registration can retry.
        ru.momento.app.data.PushTokenStore.accessToken = token
        ru.momento.app.data.PushTokenStore.tryUpload(appContext)
        // A cached, server-verified identity permits offline use of this account's archive.
        // Never replace it with an unverified JWT claim or a different server identity.
        val verified = withContext(Dispatchers.IO) {
            runCatching { authClient.authenticatedUserId(token) }.getOrNull()
        }
        if (verified != null) {
            val cached = sessionVault.readVerifiedAccountId()
            if (cached != null && cached != verified) {
                withContext(Dispatchers.IO) { sessionVault.clear() }
                authSession = null
                return@LaunchedEffect
            }
            val bound = withContext(Dispatchers.IO) { sessionVault.bindVerifiedAccountId(token, verified) }
            if (bound) verifiedAccountId = verified
        }
    }
    if (verifiedAccountId == null && !localMode) {
        Text("Для первого входа в архив нужен интернет. После подтверждения аккаунта архив будет доступен офлайн.",
            modifier = Modifier.padding(24.dp))
        return
    }
    val accountId = if (localMode) ru.momento.app.data.LocalAccountStore.ensure(context) else verifiedAccountId!!
    var remindersEnabled by remember(accountId) { mutableStateOf(ru.momento.app.data.RoomAlarmScheduler.isAccountEnabled(context)) }
    var reminderSettings by remember(accountId) { mutableStateOf(ru.momento.app.data.RoomAlarmScheduler.currentSettings(context)) }
    LaunchedEffect(accountId) {
        ru.momento.app.data.RoomAlarmScheduler.setAccount(context, accountId)
        remindersEnabled = ru.momento.app.data.RoomAlarmScheduler.isAccountEnabled(context)
    }
    val database = remember(context, accountId) { LocalMomentDatabase(context, accountId) }
    val spacesDatabase = remember(context, accountId) { LocalSpaceDatabase(context, accountId) }
    val savedMoments = remember(accountId) { mutableStateListOf<LocalMoment>() }
    val uploadClient = remember { MomentoApiClient() }
    var maxMomentDurationMs by remember(accountId) { mutableStateOf(2000) }
    LaunchedEffect(authSession?.accessToken, localMode, accountId) {
        maxMomentDurationMs = 2000
        val token = authSession?.accessToken ?: return@LaunchedEffect
        if (localMode) return@LaunchedEffect
        maxMomentDurationMs = runCatching { uploadClient.getMaxMomentDurationMs(token) }.getOrDefault(2000)
    }
    var uploadingMomentId by remember(accountId) { mutableStateOf<String?>(null) }
    val localSpaces = remember(accountId) { mutableStateListOf<LocalSpace>() }
    var publicRoomId by remember(accountId) { mutableStateOf<String?>(null) }
    var activeRoomId by rememberSaveable(accountId) { mutableStateOf<String?>(null) }
    var pendingNotificationRoom by rememberSaveable { mutableStateOf(initialRoom) }
    var activeRoomLinks by remember(accountId) { mutableStateOf(emptyList<ru.momento.app.data.RoomMomentLink>()) }
    var roomReactions by remember(accountId) { mutableStateOf(emptyMap<String, List<String>>()) }
    var roomReactionCounts by remember(accountId) { mutableStateOf(emptyMap<String, List<ru.momento.app.network.RemoteReactionCount>>()) }
    var roomChat by remember(accountId) { mutableStateOf(emptyList<Pair<String, Long>>()) }
    var roomPinned by remember(accountId) { mutableStateOf(emptyList<String>()) }
    var roomComments by remember(accountId) { mutableStateOf(emptyMap<String, List<String>>()) }
    var roomCapsules by remember(accountId) { mutableStateOf(emptyList<Triple<String, String, Long>>()) }
    fun refreshRoomLinks(roomId: String) {
        scope.launch {
            activeRoomLinks = withContext(Dispatchers.IO) { spacesDatabase.momentsForRoom(roomId) }
            roomReactions = withContext(Dispatchers.IO) { spacesDatabase.reactionsFor(activeRoomLinks.map { it.momentId }) }
            val remoteRoomId = localSpaces.firstOrNull { it.id == roomId }?.remoteId
            val accessToken = authSession?.accessToken
            if (!localMode && !remoteRoomId.isNullOrBlank() && !accessToken.isNullOrBlank()) {
                runCatching { uploadClient.listSpaceReactionData(accessToken, remoteRoomId) }
                    .onSuccess { data ->
                    val remote = data.mine
                    val summary = data.summary
                    val emojiByReaction = mapOf("HEART" to "❤️", "SMILE" to "😂", "WOW" to "😮")
                    roomReactions = remote.mapNotNull { (remoteId, value) ->
                        val localId = savedMoments.firstOrNull { it.remoteMomentId == remoteId }?.id ?: return@mapNotNull null
                        localId to listOfNotNull(emojiByReaction[value] ?: value.takeIf { it.startsWith("CUSTOM:") })
                    }.toMap()
                    roomReactionCounts = summary.mapNotNull { (remoteId, counts) ->
                        val localId = savedMoments.firstOrNull { it.remoteMomentId == remoteId }?.id ?: return@mapNotNull null
                        localId to counts
                    }.toMap()
                }
            } else roomReactionCounts = emptyMap()
            roomChat = withContext(Dispatchers.IO) { spacesDatabase.chatFor(roomId) }
            roomPinned = withContext(Dispatchers.IO) { spacesDatabase.pinnedMoments(roomId) }
            roomComments = withContext(Dispatchers.IO) {
                activeRoomLinks.map { it.momentId }.associateWith { spacesDatabase.commentsFor(it) }
            }
            roomCapsules = withContext(Dispatchers.IO) { spacesDatabase.capsulesFor(roomId) }
        }
    }
    fun openRoom(roomId: String) {
        activeRoomId = roomId
        refreshRoomLinks(roomId)
        selectedTab = Tab.ROOM_DETAIL
    }
    LaunchedEffect(pendingNotificationRoom, localSpaces.map { it.id to it.remoteId }) {
        val requestedRoom = pendingNotificationRoom ?: return@LaunchedEffect
        val room = localSpaces.firstOrNull { it.id == requestedRoom || it.remoteId == requestedRoom }
            ?: return@LaunchedEffect
        pendingNotificationRoom = null
        activeRoomId = room.id
        refreshRoomLinks(room.id)
        selectedTab = Tab.ROOM_DETAIL
    }
    LaunchedEffect(authSession?.accessToken, pendingInviteToken, localMode, spacesDatabase) {
        val inviteToken = pendingInviteToken ?: return@LaunchedEffect
        val accessToken = authSession?.accessToken
        if (accessToken.isNullOrBlank() || localMode) {
            archiveError = "Тебя пригласили в комнату. Войди в MOMENTO с аккаунтом, чтобы принять приглашение."
            return@LaunchedEffect
        }
        val joined = runCatching {
            val remoteId = withContext(Dispatchers.IO) { uploadClient.acceptInvite(accessToken, inviteToken) }
            val remote = withContext(Dispatchers.IO) { uploadClient.listSpaces(accessToken) }
                .firstOrNull { it.id == remoteId }
                ?: throw IllegalStateException("Комната присоединена, но не появилась в списке сервера")
            withContext(Dispatchers.IO) {
                spacesDatabase.importRemoteRoom(remote.id, remote.name, remote.description, remote.visibility)
            }
        }
        joined.onSuccess { localRoom ->
            val rooms = withContext(Dispatchers.IO) { spacesDatabase.getSpaces() }
            localSpaces.clear()
            localSpaces.addAll(rooms)
            activeRoomId = localRoom.id
            selectedTab = Tab.MINE
            pendingInviteToken = null
            archiveError = "Ты присоединился к комнате «${localRoom.name}». Открой её, чтобы загрузить общую видеоленту; последние просмотренные моменты сохраняются в локальном кеше."
        }.onFailure { error ->
            pendingInviteToken = null
            archiveError = "Не удалось принять приглашение: ${error.message ?: "ссылка недействительна или срок истёк"}"
        }
    }
    // Resume only owner-approved QUEUED uploads; no automatic publication to rooms.
    LaunchedEffect(database, accountId) {
        val queued = withContext(Dispatchers.IO) { database.queuedMoments().isNotEmpty() }
        if (queued) ru.momento.app.data.MomentUploadWorker.enqueue(context, accountId)
    }
    LaunchedEffect(database) {
        val records = withContext(Dispatchers.IO) { database.recoverUnindexedCaptures(context); database.getMoments() }
        savedMoments.clear()
        savedMoments.addAll(records)
    }
    LaunchedEffect(spacesDatabase, authSession?.accessToken, localMode) {
        var rooms = withContext(Dispatchers.IO) { spacesDatabase.getSpaces() }
        val token = authSession?.accessToken
        if (!localMode && !token.isNullOrBlank()) {
            // Local room IDs are stable idempotency keys; a retry after network loss
            // returns the same server room instead of creating duplicates.
            rooms.filter { it.remoteId.isNullOrBlank() }.forEach { localRoom ->
                runCatching {
                    uploadClient.createSyncedRoom(
                        token, localRoom.id, localRoom.name, localRoom.description,
                        if (localRoom.visibility == "PUBLIC") "PUBLIC" else "PRIVATE"
                    )
                }.onSuccess { remoteId ->
                    withContext(Dispatchers.IO) { spacesDatabase.saveRemoteId(localRoom.id, remoteId) }
                }
            }
            runCatching { uploadClient.listSpaces(token) }.onSuccess { remoteRooms ->
                remoteRooms.forEach { remote ->
                    withContext(Dispatchers.IO) {
                        spacesDatabase.importRemoteRoom(remote.id, remote.name, remote.description, remote.visibility)
                    }
                }
            }
            rooms = withContext(Dispatchers.IO) { spacesDatabase.getSpaces() }
            val shouldEnqueueRoomSync = withContext(Dispatchers.IO) {
                val records = database.getMoments()
                val pending = database.roomSyncItems().toSet()
                var queued = false
                rooms.forEach { room ->
                    spacesDatabase.momentsForRoom(room.id).forEach linkLoop@ { link ->
                        val moment = records.firstOrNull { it.id == link.momentId } ?: return@linkLoop
                        val syncKey = moment.id to room.id
                        if (syncKey in pending) return@linkLoop
                        if (moment.remoteMomentId != null) {
                            database.markForRoomSync(moment.id, room.id)
                            queued = true
                        } else if (moment.uploadState != LocalMomentDatabase.UPLOAD_FAILED) {
                            database.markForRoomSync(moment.id, room.id)
                            if (moment.uploadState != LocalMomentDatabase.UPLOAD_QUEUED &&
                                moment.uploadState != LocalMomentDatabase.UPLOAD_UPLOADING) {
                                database.queueUpload(moment.id)
                            }
                            queued = true
                        }
                    }
                }
                queued
            }
            val needsRoomMetadataSync = rooms.any { it.remoteId.isNullOrBlank() }
            if (shouldEnqueueRoomSync || needsRoomMetadataSync) {
                ru.momento.app.data.MomentUploadWorker.enqueue(context, accountId)
            }
        }
        localSpaces.clear()
        localSpaces.addAll(rooms)
        if (activeRoomId == null || rooms.none { it.id == activeRoomId }) {
            activeRoomId = rooms.firstOrNull { it.status != "COMPLETED" && it.status != "DELETED" }?.id
        }
        ru.momento.app.data.RoomAlarmScheduler.reconcile(
            context, rooms.filter { it.status != "COMPLETED" && it.status != "DELETED" }.map { it.id }.toSet()
        )
    }
    // WorkManager writes to SQLite outside Compose state. Refresh only while the
    // archive is visible and uploads are pending; otherwise the UI can show
    // "Отправляется" forever after the background worker has finished.
    LaunchedEffect(database, selectedTab) {
        if (selectedTab != Tab.ARCHIVE) return@LaunchedEffect
        while (true) {
            delay(2_000L)
            val latest = withContext(Dispatchers.IO) { database.getMoments() }
            if (latest != savedMoments.toList()) {
                savedMoments.clear()
                savedMoments.addAll(latest)
            }
        }
    }

    val captureSnackbar = remember(accountId) { androidx.compose.material3.SnackbarHostState() }
    val mainTabs = listOf(Tab.SPACES, Tab.CREATE, Tab.MINE, Tab.SEARCH, Tab.PROFILE)
    val reduced = carouselMotionReduced()
    val entrance = remember(selectedTab, reduced) {
        androidx.compose.animation.core.Animatable(if (reduced || selectedTab !in mainTabs) 1f else 0f)
    }
    LaunchedEffect(entrance) {
        if (entrance.value < 1f) entrance.animateTo(1f, androidx.compose.animation.core.tween(210))
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { androidx.compose.material3.SnackbarHost(captureSnackbar) },
        topBar = {
            if (selectedTab != Tab.RECORD) TopAppBar(
                title = {
                    Text("MOMENTO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, letterSpacing = 2.sp)
                },
                actions = {
                    if (selectedTab == Tab.PROFILE) {
                        TextButton(onClick = toggleTheme) { Text(if (dark) "Светлая тема" else "Тёмная тема") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            val selectedMainTab = mainTabs.indexOf(selectedTab).let { index ->
                if (index >= 0) index else if (selectedTab in setOf(Tab.SUBSCRIPTIONS, Tab.PLANS, Tab.MODERATION, Tab.ARCHIVE, Tab.CALENDAR, Tab.CAPSULES, Tab.TIPS, Tab.CHANGELOG)) 4 else 0
            }
            if (selectedTab != Tab.RECORD) MomentoNavigationBar(selectedMainTab) { index ->
                selectedTab = mainTabs[index]
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).graphicsLayer {
            alpha = .72f + .28f * entrance.value
            translationY = 10.dp.toPx() * (1f - entrance.value)
        }) {
            archiveError?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth().padding(12.dp))
            }
            when (selectedTab) {
            Tab.SPACES -> LiveHomeScreen(
                rooms = localSpaces,
                activeRoomId = activeRoomId,
                onRecord = { selectedTab = Tab.RECORD },
                onCreate = { selectedTab = Tab.CREATE },
                onMine = { selectedTab = Tab.MINE },
                onOpen = ::openRoom
            )
            Tab.SUBSCRIPTIONS -> {
                val opened = publicRoomId
                val token = authSession?.accessToken
                if (token.isNullOrBlank()) SubscriptionsPlaceholderScreen()
                else if (opened == null) SubscriptionsScreen(token, uploadClient,
                    onOpenRoom = { publicRoomId = it })
                else PublicRoomScreen(token, opened, uploadClient,
                    onBack = { publicRoomId = null })
            }
            Tab.PLANS -> {
                val token = authSession?.accessToken.orEmpty()
                if (token.isNotBlank()) RuStoreSubscriptionScreen(
                    accessToken = token,
                    accountId = accountId,
                    api = uploadClient,
                    onBack = { selectedTab = Tab.PROFILE }
                ) else {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Для оформления подписки войди в аккаунт MOMENTO.")
                        Button(onClick = { selectedTab = Tab.PROFILE }) { Text("Вернуться в профиль") }
                    }
                }
            }
            Tab.MODERATION -> {
                val token = authSession?.accessToken.orEmpty()
                if (token.isNotBlank()) SafetyModerationScreen(
                    accessToken = token,
                    api = uploadClient,
                    onBack = { selectedTab = Tab.PROFILE }
                ) else {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Для модерации нужно войти в аккаунт.")
                        Button(onClick = { selectedTab = Tab.PROFILE }) { Text("Вернуться в профиль") }
                    }
                }
            }
            Tab.MINE -> {
                var engagementScores by remember(localSpaces) { mutableStateOf(emptyMap<String, Int>()) }
                var authorLevelText by remember(savedMoments.size) { mutableStateOf("Новичок") }
                LaunchedEffect(localSpaces, savedMoments.size) {
                    engagementScores = withContext(Dispatchers.IO) {
                        localSpaces.associate { room -> room.id to spacesDatabase.engagementScore(room.id) }
                    }
                    authorLevelText = spacesDatabase.authorLevel(savedMoments.size, 0)
                }
                MyRoomsScreen(localSpaces, onCreate = { selectedTab = Tab.CREATE }, onOpen = ::openRoom,
                    engagement = engagementScores,
                    authorLevel = authorLevelText,
                    referralBadge = true, onRecord = { selectedTab = Tab.RECORD }
                )
            }
            Tab.SEARCH -> RoomSearchScreen(localSpaces, onOpen = ::openRoom)
            Tab.CREATE -> CreateRoomScreen(
                onSave = { name, description, visibility, topic, icon ->
                    scope.launch {
                        val result = runCatching {
                            withContext(Dispatchers.IO) { spacesDatabase.createRoom(name, description, visibility, topic, icon) }
                        }
                        result.onSuccess { localRoom ->
                            localSpaces.add(0, localRoom)
                            activeRoomId = localRoom.id
                            archiveError = null
                            selectedTab = Tab.MINE
                            val token = authSession?.accessToken
                            if (token != null && !localMode) {
                                runCatching {
                                    val remoteId = uploadClient.createSyncedRoom(
                                        token, localRoom.id, localRoom.name, localRoom.description,
                                        if (localRoom.visibility == "PUBLIC") "PUBLIC" else "PRIVATE"
                                    )
                                    withContext(Dispatchers.IO) { spacesDatabase.saveRemoteId(localRoom.id, remoteId) }
                                    localSpaces.clear()
                                    localSpaces.addAll(withContext(Dispatchers.IO) { spacesDatabase.getSpaces() })
                                }.onSuccess {
                                    archiveError = "Комната создана и синхронизирована с сервером."
                                }.onFailure { error ->
                                    archiveError = "Комната сохранена на устройстве, но синхронизация с сервером не удалась: ${error.message ?: "ошибка сети"}. Повтори её позже."
                                }
                                // WorkManager retries room metadata creation when connectivity returns.
                                ru.momento.app.data.MomentUploadWorker.enqueue(context, accountId)
                            }
                        }.onFailure { archiveError = "Не удалось сохранить комнату: ${it.message ?: "ошибка базы данных"}" }
                    }
                },
                onCancel = { selectedTab = Tab.SPACES }
            )
            Tab.ROOM_DETAIL -> {
                val room = localSpaces.firstOrNull { it.id == activeRoomId }
                if (room != null) {
                    LaunchedEffect(room.id, room.remoteId, authSession?.accessToken, localMode) {
                        val token = authSession?.accessToken
                        val remoteRoomId = room.remoteId
                        if (!localMode && !token.isNullOrBlank() && !remoteRoomId.isNullOrBlank()) {
                            runCatching { uploadClient.listRoomChatMessages(token, remoteRoomId) }
                                .onSuccess { messages ->
                                    roomChat = messages.map { message ->
                                        val timestamp = runCatching { java.time.Instant.parse(message.createdAt).toEpochMilli() }
                                            .getOrDefault(System.currentTimeMillis())
                                        "${message.displayName}: ${message.body}" to timestamp
                                    }
                                }
                                .onFailure { error ->
                                    archiveError = "Не удалось загрузить чат комнаты: ${error.message ?: "ошибка сервера"}"
                                }
                        } else {
                            roomChat = withContext(Dispatchers.IO) { spacesDatabase.chatFor(room.id) }
                        }
                    }
                }
                if (room == null) Text("Комната не найдена") else key(accountId, room.id, room.remoteId) { RoomMomentsScreen(
                    room, savedMoments, activeRoomLinks,
                    onRemove = { id -> scope.launch {
                        withContext(Dispatchers.IO) { spacesDatabase.removeMoment(room.id, id) }; refreshRoomLinks(room.id)
                    } },
                    onSeries = { id, series -> scope.launch {
                        withContext(Dispatchers.IO) { spacesDatabase.setSeries(room.id, id, series) }; refreshRoomLinks(room.id)
                    } },
                    onPlay = { selectedTab = Tab.ROOM_PLAYER },
                    onRecord = { selectedTab = Tab.RECORD },
                    onPublish = {
                        scope.launch {
                            val result = runCatching { withContext(Dispatchers.IO) {
                                spacesDatabase.requestPublication(room.id)
                                spacesDatabase.momentsForRoom(room.id).forEach { link ->
                                    database.markForRoomSync(link.momentId,room.id)
                                    val moment = database.getMomentForSync(link.momentId)
                                    if (moment?.remoteMomentId == null) database.queueUpload(link.momentId)
                                }
                            } }
                            result.onSuccess {
                                localSpaces.clear(); localSpaces.addAll(withContext(Dispatchers.IO) { spacesDatabase.getSpaces() })
                                ru.momento.app.data.MomentUploadWorker.enqueue(context,accountId)
                                archiveError = "Публикация поставлена в очередь. Локальные файлы сохранены."
                            }.onFailure { archiveError = "Не удалось поставить в очередь: ${it.message}" }
                        }
                    },
                    onBack = { selectedTab = Tab.MINE },
                    reactions = roomReactions,
                    reactionCounts = roomReactionCounts,
                    chat = roomChat,
                    onReact = { momentId, emoji -> scope.launch {
                        val moment = savedMoments.firstOrNull { it.id == momentId }
                        val token = authSession?.accessToken
                        val remoteMomentId = moment?.remoteMomentId
                        val reaction = when (emoji) { "❤️" -> "HEART"; "😂" -> "SMILE"; "😮" -> "WOW"; else -> null }
                        val customEmojiId = emoji.takeIf { it.startsWith("CUSTOM:") }?.removePrefix("CUSTOM:")
                        val reactionKey = customEmojiId?.let { "CUSTOM:" + it } ?: reaction
                        if (!localMode && !token.isNullOrBlank() && !remoteMomentId.isNullOrBlank()) {
                            if (reactionKey == null) {
                                archiveError = "Этот тип реакции пока недоступен на сервере."
                            } else {
                                runCatching {
                                    val remoteRoomId = room.remoteId
                                        ?: throw IllegalStateException("Комната ещё синхронизируется")
                                    val current = uploadClient.listSpaceReactions(token, remoteRoomId)
                                    if (current[remoteMomentId] == reactionKey) {
                                        uploadClient.removeMomentReaction(token, remoteMomentId)
                                    } else if (customEmojiId != null) {
                                        uploadClient.setMomentCustomReaction(token, remoteMomentId, customEmojiId)
                                    } else {
                                        uploadClient.setMomentReaction(token, remoteMomentId, reaction!!)
                                    }
                                    uploadClient.listSpaceReactionData(token, remoteRoomId)
                                }.onSuccess { data ->
                                    val remote = data.mine
                                    val summary = data.summary
                                    val emojiByReaction = mapOf("HEART" to "❤️", "SMILE" to "😂", "WOW" to "😮")
                                    roomReactions = remote.mapNotNull { (remoteId, value) ->
                                        val localId = savedMoments.firstOrNull { it.remoteMomentId == remoteId }?.id ?: return@mapNotNull null
                                        localId to listOfNotNull(emojiByReaction[value] ?: value.takeIf { it.startsWith("CUSTOM:") })
                                    }.toMap()
                                    roomReactionCounts = summary.mapNotNull { (remoteId, counts) ->
                                        val localId = savedMoments.firstOrNull { it.remoteMomentId == remoteId }?.id ?: return@mapNotNull null
                                        localId to counts
                                    }.toMap()
                                    archiveError = null
                                }.onFailure { failure ->
                                    archiveError = "Не удалось сохранить реакцию: ${failure.message ?: "ошибка сервера"}"
                                }
                            }
                        } else {
                            withContext(Dispatchers.IO) { spacesDatabase.toggleReaction(momentId, emoji) }
                            roomReactions = withContext(Dispatchers.IO) { spacesDatabase.reactionsFor(activeRoomLinks.map { it.momentId }) }
                        }
                    } },
                    onSendChat = { text -> scope.launch {
                        val token = authSession?.accessToken
                        val remoteRoomId = room.remoteId
                        if (!localMode && !token.isNullOrBlank() && !remoteRoomId.isNullOrBlank()) {
                            runCatching {
                                uploadClient.sendRoomChatMessage(token, remoteRoomId, text)
                                uploadClient.listRoomChatMessages(token, remoteRoomId)
                            }.onSuccess { messages ->
                                roomChat = messages.map { message ->
                                    val timestamp = runCatching { java.time.Instant.parse(message.createdAt).toEpochMilli() }
                                        .getOrDefault(System.currentTimeMillis())
                                    "${message.displayName}: ${message.body}" to timestamp
                                }
                                archiveError = null
                            }.onFailure { error ->
                                archiveError = "Не удалось отправить сообщение в чат: ${error.message ?: "ошибка сервера"}"
                            }
                        } else {
                            withContext(Dispatchers.IO) { spacesDatabase.postChatMessage(room.id, text) }
                            roomChat = withContext(Dispatchers.IO) { spacesDatabase.chatFor(room.id) }
                        }
                    } },
                    pinned = roomPinned,
                    comments = roomComments,
                    capsules = roomCapsules,
                    onPin = { momentId -> scope.launch {
                        withContext(Dispatchers.IO) { spacesDatabase.togglePin(room.id, momentId) }
                        roomPinned = withContext(Dispatchers.IO) { spacesDatabase.pinnedMoments(room.id) }
                    } },
                    onComplaint = { momentId -> scope.launch {
                        val ok = withContext(Dispatchers.IO) { spacesDatabase.fileComplaint(momentId, "user_report") }
                        archiveError = if (ok) "Жалоба отправлена. Момент будет скрыт после 3 жалоб." else "Не удалось отправить жалобу."
                    } },
                    onComment = { momentId, text -> scope.launch {
                        val moment = savedMoments.firstOrNull { it.id == momentId }
                        val accessToken = authSession?.accessToken
                        val remoteMomentId = moment?.remoteMomentId
                        if (!localMode && !accessToken.isNullOrBlank() && !remoteMomentId.isNullOrBlank()) {
                            runCatching {
                                uploadClient.createMomentComment(accessToken, remoteMomentId, text)
                                uploadClient.listMomentComments(accessToken, remoteMomentId)
                            }.onSuccess { remoteComments ->
                                roomComments = roomComments + (momentId to remoteComments.map { "${it.displayName}: ${it.body}" })
                            }.onFailure { failure ->
                                archiveError = "Не удалось отправить комментарий: ${failure.message ?: "ошибка сервера"}"
                            }
                        } else {
                            withContext(Dispatchers.IO) { spacesDatabase.addComment(momentId, text) }
                            roomComments = withContext(Dispatchers.IO) {
                                activeRoomLinks.map { it.momentId }.associateWith { spacesDatabase.commentsFor(it) }
                            }
                        }
                    } },
                    onInvite = { scope.launch {
                        val token = authSession?.accessToken
                        if (token.isNullOrBlank() || localMode) {
                            archiveError = "Для настоящей ссылки-приглашения войди в аккаунт и подключись к серверу. Локальный код не создаётся, чтобы не выдавать неработающую ссылку."
                        } else {
                            runCatching {
                                val remoteId = room.remoteId ?: uploadClient.createSyncedRoom(
                                    token, room.id, room.name, room.description,
                                    if (room.visibility == "PUBLIC") "PUBLIC" else "PRIVATE"
                                ).also { createdId ->
                                    withContext(Dispatchers.IO) { spacesDatabase.saveRemoteId(room.id, createdId) }
                                    localSpaces.clear()
                                    localSpaces.addAll(withContext(Dispatchers.IO) { spacesDatabase.getSpaces() })
                                }
                                uploadClient.createInvite(token, remoteId).inviteUrl
                            }.onSuccess { inviteUrl ->
                                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, inviteUrl)
                                }
                                context.startActivity(android.content.Intent.createChooser(share, "Пригласить в MOMENTO"))
                                archiveError = "Ссылка-приглашение создана. Её можно отправить участникам комнаты."
                            }.onFailure { error ->
                                archiveError = "Не удалось создать ссылку: ${error.message ?: "ошибка сервера"}"
                            }
                        }
                    } },
                    onCapsule = { momentId -> scope.launch {
                        val openAt = System.currentTimeMillis() + 365L * 24 * 60 * 60 * 1000
                        withContext(Dispatchers.IO) { spacesDatabase.createCapsule(room.id, momentId, openAt) }
                        roomCapsules = withContext(Dispatchers.IO) { spacesDatabase.capsulesFor(room.id) }
                    } },
                    remoteRoomId = room.remoteId,
                    accessToken = authSession?.accessToken,
                    apiClient = uploadClient,
                    cacheNamespace = accountId,
                    localSpacesDatabase = spacesDatabase
                ) }
            }
            Tab.ROOM_PLAYER -> {
                val room = localSpaces.firstOrNull { it.id == activeRoomId }
                if (room == null) Text("Комната не найдена") else RoomVlogPlayer(
                    room, activeRoomLinks.mapNotNull { link -> savedMoments.firstOrNull { it.id == link.momentId } },
                    onBack = { selectedTab = Tab.ROOM_DETAIL }
                )
            }
            Tab.ARCHIVE -> ArchiveScreen(PaddingValues(0.dp), savedMoments.toList(), uploadingMomentId) { moment ->
                if (uploadingMomentId != null || authSession?.accessToken.isNullOrBlank()) return@ArchiveScreen
                uploadingMomentId = moment.id
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { database.queueUpload(moment.id) }
                        // A single WorkManager owner handles all network uploads.
                        // UI must never race it with a second direct HTTP request.
                        ru.momento.app.data.MomentUploadWorker.enqueue(context, accountId)
                    }
                    archiveError = if (result.isFailure) "Не удалось поставить момент в очередь." else null
                    savedMoments.clear()
                    savedMoments.addAll(withContext(Dispatchers.IO) { database.recoverUnindexedCaptures(context); database.getMoments() })
                    uploadingMomentId = null
                }
            }
            Tab.CALENDAR -> LifeCalendarScreen(savedMoments, authSession?.accessToken.orEmpty(), uploadClient)
            Tab.TIPS -> ShootingTipsScreen(onBack = { selectedTab = Tab.PROFILE })
            Tab.CHANGELOG -> ChangelogScreen(onBack = { selectedTab = Tab.PROFILE })
            Tab.CAPSULES -> CapsulesScreen(authSession?.accessToken.orEmpty(), remember { ru.momento.app.network.MomentoApiClient() })
            Tab.RECORD -> CameraScreen(
                verifiedOwnerId = accountId,
                maxDurationMs = maxMomentDurationMs.toLong(),
                roomNames = localSpaces.map { it.id to it.name },
                selectedRoomId = activeRoomId,
                onRoomSelected = { activeRoomId = it },
                onSaved = { file, durationMillis ->
                    val record = withContext(Dispatchers.IO) { database.insertMoment(file, durationMillis) }
                    archiveError = null
                    savedMoments.add(0, record)
                    if (activeRoomId != null) {
                        val roomId = activeRoomId!!
                        val attached = runCatching { withContext(Dispatchers.IO) { spacesDatabase.addMoment(roomId, record.id) } }
                            .onFailure { archiveError = "Видео сохранено, но не добавлено в комнату" }.isSuccess
                        // Adding a moment to any room is an explicit sync action.
                        // Private rooms sync too; public discovery still requires explicit publication.
                        if (attached && authSession?.accessToken != null && !localMode) {
                            val queued = runCatching { withContext(Dispatchers.IO) {
                                database.markForRoomSync(record.id, roomId)
                                database.queueUpload(record.id)
                            } }.isSuccess
                            if (queued) {
                                ru.momento.app.data.MomentUploadWorker.enqueue(context, accountId)
                                scope.launch { captureSnackbar.showSnackbar("Сохранено на устройстве · отправка в очереди") }
                            } else archiveError = "Момент сохранён локально, но не поставлен в очередь."
                        } else if (attached) {
                            scope.launch { captureSnackbar.showSnackbar("Сохранено в комнате на устройстве") }
                        }
                        refreshRoomLinks(roomId)
                        selectedTab = Tab.ROOM_DETAIL
                    } else {
                        selectedTab = Tab.ARCHIVE
                        scope.launch { captureSnackbar.showSnackbar("Сохранено в личном архиве") }
                    }
                },
                onClose = { selectedTab = if (activeRoomId != null) Tab.ROOM_DETAIL else Tab.PROFILE }
            )
            Tab.PROFILE -> ProfileExperience(
                moments = savedMoments,
                roomCount = localSpaces.size,
                publicRoomCount = localSpaces.count { it.visibility == "PUBLIC" },
                accountId = accountId,
                accessToken = authSession?.accessToken.orEmpty(),
                api = uploadClient,
                heading = { MomentoScreenHeading("Профиль") },
                onOpenModeration = { selectedTab = Tab.MODERATION },
                avatarSection = { VideoAvatarSection(savedMoments) },
                customEmojiSection = {
                    val token = authSession?.accessToken.orEmpty()
                    if (!localMode && token.isNotBlank()) {
                        CustomEmojiManager(token, uploadClient)
                    } else {
                        Text("Кастомные эмодзи доступны после входа в аккаунт и подключения сервера.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                authSection = { if (localMode) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Локальный аккаунт", style = MaterialTheme.typography.titleMedium)
                        Text("Приложение работает без сервера: запись, комнаты и архив сохраняются на устройстве. Публикация и подписки появятся после подключения сервера.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { localMode = false }, modifier = Modifier.fillMaxWidth()) { Text("Выйти из локального аккаунта") }
                        var confirmDelete by remember { mutableStateOf(false) }
                        if (confirmDelete) {
                            Text("Удалить аккаунт и все данные без возможности восстановления?", color = MaterialTheme.colorScheme.error)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val ok = AccountDeletion.deleteEverything(context, accountId)
                                    if (ok) { localMode = false; guestMode = false; ageConfirmed = false; consentGiven = false }
                                }) { Text("Да, удалить всё") }
                                TextButton(onClick = { confirmDelete = false }) { Text("Отмена") }
                            }
                        } else {
                            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("Удалить аккаунт и данные", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                } else ProfileAuthSection(
                    accessToken = authSession?.accessToken.orEmpty(),
                    client = authClient,
                    busy = logoutBusy,
                    onLogout = {
                        logoutBusy = true
                        scope.launch {
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    ru.momento.app.data.PushTokenStore.unregister(context, authSession?.accessToken.orEmpty())
                                }
                            }
                            ru.momento.app.data.PushTokenStore.accessToken = null
                            runCatching {
                                withContext(Dispatchers.IO) { authClient.logout(authSession?.refreshToken.orEmpty()) }
                            }
                            runCatching {
                                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                            }
                            if (ru.momento.app.BuildConfig.VK_CLIENT_ID.isNotBlank()) {
                                runCatching {
                                    VKID.instance.logout(object : VKIDLogoutCallback {
                                        override fun onSuccess() = Unit
                                        override fun onFail(fail: VKIDLogoutFail) = Unit
                                    })
                                }
                            }
                            withContext(Dispatchers.IO) { sessionVault.clear() }
                            ru.momento.app.data.RoomAlarmScheduler.disableAll(context)
                            authSession = null
                            logoutBusy = false
                        }
                    }
                ) },
                reminderCard = { MomentoReminderPolicyCard(
                    enabled = remindersEnabled,
                    onToggle = { enabled ->
                        if (enabled) {
                            ru.momento.app.data.RoomAlarmScheduler.setEnabled(context, true)
                            remindersEnabled = true
                            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            ru.momento.app.data.RoomAlarmScheduler.setEnabled(context, false)
                            remindersEnabled = false
                        }
                    },
                    permissionGranted = android.os.Build.VERSION.SDK_INT < 33 ||
                        androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                ) },
                reminderSettings = { MomentoReminderSettingsCard(
                    count = reminderSettings.count, startMinute = reminderSettings.startMinute,
                    endMinute = reminderSettings.endMinute, minGap = reminderSettings.minGap,
                    onChange = { c, st, e, g ->
                        ru.momento.app.data.RoomAlarmScheduler.updateSettings(context, c, st, e, g)
                        reminderSettings = ru.momento.app.data.RoomAlarmScheduler.currentSettings(context)
                    }
                ) },
                onOpenSubscriptions = { publicRoomId = null; selectedTab = Tab.SUBSCRIPTIONS },
                onOpenPlans = { selectedTab = Tab.PLANS },
                onOpenArchive = { selectedTab = Tab.ARCHIVE },
                onOpenCalendar = { selectedTab = Tab.CALENDAR },
                onOpenCapsules = { selectedTab = Tab.CAPSULES },
                onOpenTips = { selectedTab = Tab.TIPS },
                onOpenChangelog = { selectedTab = Tab.CHANGELOG },
                onRecord = { activeRoomId = null; selectedTab = Tab.RECORD }
            )
        }
    }
    }
}

@Composable
private fun HomeScreen(
    padding: PaddingValues,
    moments: List<LocalMoment>,
    roomCount: Int,
    onRecordClick: () -> Unit,
    onArchiveClick: () -> Unit,
    onRoomsClick: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Твоя жизнь — в моментах", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Сохраняй короткие видео и делись ими с близкими.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onRecordClick() },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Поймай момент", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("Всего несколько секунд — воспоминание останется с тобой.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(Modifier.size(54.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
        item { SectionTitle("Недавние моменты", "Всего сохранено: ${moments.size}") }
        if (moments.isEmpty()) {
            item { EmptyCard("Твои первые моменты появятся здесь") }
        } else {
            items(moments.take(3), key = { "home_${it.id}" }) { moment ->
                Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onArchiveClick)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(SimpleDateFormat("d MMMM yyyy · HH:mm", Locale("ru", "RU"))
                            .format(Date(moment.capturedAtMillis)), fontWeight = FontWeight.SemiBold)
                        Text("${moment.durationMillis / 1000.0} сек · Открыть в архиве",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onRoomsClick)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Твои комнаты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (roomCount == 0) "Пока нет комнат · Создать комнату"
                         else "Комнат на устройстве: $roomCount · Открыть",
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun ArchiveScreen(
    padding: PaddingValues,
    moments: List<LocalMoment>,
    uploadingMomentId: String?,
    onUpload: (LocalMoment) -> Unit
) {
    if (moments.isEmpty()) {
        SimpleScreen(padding, "Мой архив", "Здесь будут храниться твои моменты по датам. Запиши первый момент — он появится здесь.")
        return
    }
    val thumbnails = remember { ArchiveThumbnails() }
    val zone = java.time.ZoneId.systemDefault()
    val days = remember(moments, zone) { archiveDays(moments, zone) }
    val dateLabel = remember {
        java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru-RU"))
    }
    var selectedMomentId by remember { mutableStateOf<String?>(null) }
    var selectedDay by remember { mutableStateOf<java.time.LocalDate?>(null) }
    val playbackMoments = selectedDay?.let { days[it].orEmpty() } ?: moments
    val selectedIndex = playbackMoments.indexOfFirst { it.id == selectedMomentId }
    playbackMoments.getOrNull(selectedIndex)?.let { moment ->
        val previous = playbackMoments.getOrNull(selectedIndex - 1)
        val next = playbackMoments.getOrNull(selectedIndex + 1)
        ArchiveMomentPlayer(
            file = moment.file,
            title = selectedDay?.let { "${it.format(dateLabel)} · ${selectedIndex + 1}/${playbackMoments.size}" }
                ?: SimpleDateFormat("d MMMM · HH:mm", Locale("ru", "RU")).format(Date(moment.capturedAtMillis)),
            onPrevious = previous?.let { { selectedMomentId = it.id } },
            onNext = next?.let { { selectedMomentId = it.id } },
            onDismiss = { selectedMomentId = null; selectedDay = null },
            onEnded = next?.takeIf { selectedDay != null }?.let { { selectedMomentId = it.id } }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Мой архив", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        days.forEach { (day, clips) ->
            item(key = "day-$day") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(day.format(dateLabel), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        selectedDay = day
                        selectedMomentId = clips.first().id
                    }) { Text("Смотреть день") }
                }
            }
            items(clips.asReversed(), key = { it.id }) { moment ->
                val file = moment.file
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date(moment.capturedAtMillis)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        ArchiveMomentPreview(file, thumbnails) {
                            selectedDay = null
                            selectedMomentId = moment.id
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Личный архив · ${moment.durationMillis / 1000.0} с · ${moment.byteSize / 1024} КБ", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        if (moment.uploadState == LocalMomentDatabase.UPLOAD_UPLOADED_PRIVATE) {
                            Text("Сохранено в личном облачном архиве", color = MaterialTheme.colorScheme.primary)
                        } else {
                            Button(
                                onClick = { onUpload(moment) },
                                enabled = uploadingMomentId == null && moment.file.isFile
                            ) {
                                Text(when {
                                    uploadingMomentId == moment.id -> "Добавление в очередь…"
                                    moment.uploadState == LocalMomentDatabase.UPLOAD_QUEUED -> "В очереди · повторить"
                                    moment.uploadState == LocalMomentDatabase.UPLOAD_UPLOADING -> "Отправляется · повторить позже"
                                    moment.uploadState == LocalMomentDatabase.UPLOAD_FAILED -> "Повторить загрузку"
                                    else -> "Загрузить в личный архив"
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpacesScreen(
    padding: PaddingValues,
    spaces: List<LocalSpace>,
    onCreateSpace: (String) -> Unit
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var roomName by rememberSaveable { mutableStateOf("") }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Новая комната") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Создай пространство для общих коротких видео.")
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it.take(60) },
                        label = { Text("Название комнаты") },
                        singleLine = true,
                        supportingText = { Text("До 60 символов") }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = roomName.trim().isNotEmpty(),
                    onClick = {
                        onCreateSpace(roomName)
                        roomName = ""
                        showCreateDialog = false
                    }
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Отмена") }
            }
        )
    }

    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("Комнаты", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Общие моменты с теми, кто тебе важен.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Button(onClick = { showCreateDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Создать комнату")
        }
        Spacer(Modifier.height(20.dp))
        Text("Мои комнаты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (spaces.isEmpty()) {
            EmptyCard("Здесь появятся комнаты, в которых ты участвуешь. Создай первую — для семьи, друзей или близких.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(spaces, key = { it.id }) { space ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(space.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Создана ${SimpleDateFormat("d MMM yyyy · HH:mm", Locale("ru", "RU")).format(Date(space.createdAtMillis))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Сохранена на этом устройстве · синхронизация ещё не подключена", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Приглашения и общая лента появятся после подключения сервера. Сейчас комнаты сохраняются локально — приложение не создаёт неработающие ссылки или фиктивные приглашения.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SimpleScreen(padding: PaddingValues, title: String, subtitle: String) {
    Column(
        Modifier.fillMaxSize().padding(padding).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(Modifier.fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) {
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
