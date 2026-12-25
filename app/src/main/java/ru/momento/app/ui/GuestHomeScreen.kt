package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.momento.app.BuildConfig
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteSpace
import ru.momento.app.data.LocalAccountStore
import ru.momento.app.data.LocalMomentDatabase

/** Guest is a UI state, never an implicit account or a substitute for an access token. */
@Composable
fun GuestHomeScreen(onPublish: () -> Unit, onSignIn: () -> Unit, onLeave: () -> Unit, onRecord: () -> Unit = {}) {
    var rooms by remember { mutableStateOf<List<RemoteSpace>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) } // demo catalog fills in when API is absent
    var openedRoom by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedInterest by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val api = remember { MomentoApiClient() }
    LaunchedEffect(retry, searchQuery) {
        if (!BuildConfig.MOMENTO_API_CONFIGURED) {
            // Demo catalog: lets guests explore the UI before a server exists.
            val q = searchQuery.trim()
            rooms = demoRooms().filter { q.isBlank() || it.name.contains(q, true) || it.description.contains(q, true) }
            unavailable = false
            return@LaunchedEffect
        }
        loading = true
        unavailable = false
        try {
            // Debounce guest catalog searches so every keystroke does not hit the API.
            if (searchQuery.isNotBlank()) delay(350)
            rooms = withContext(Dispatchers.IO) { api.discoverSpaces("", searchQuery.trim()) }
            unavailable = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            unavailable = true
            rooms = emptyList()
        } finally { loading = false }
    }
    if (openedRoom != null) {
        if (!BuildConfig.MOMENTO_API_CONFIGURED) {
            // Demo room: show a preview card instead of hitting the absent server.
            Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { openedRoom = null }) { Text("← Назад") }
                    Text("Демо-комната", style = MaterialTheme.typography.headlineSmall)
                    Text("Это демо-каталог без сервера. Настоящие комнаты появятся, когда сервер MOMENTO будет подключён.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return
        }
        PublicRoomScreen("", openedRoom!!, api, onBack = { openedRoom = null })
        return
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { MomentoNavigationBar(selectedTab) { selectedTab = it } }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("MOMENTO", style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            when (selectedTab) {
                0 -> {
                    MomentoSectionTitle("Жизнь в моментах", "Твои настоящие 2–5 секунд")
                    Text("Снимай короткие видео здесь и сейчас — 2–5 секунд. Без регистрации: моменты сохраняются на этом устройстве.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MomentoPrimaryAction("Записать момент", onRecord)
                    MomentoInfoCard(
                        title = "Хочешь делиться моментами?",
                        message = "Локальные моменты видны только тебе. Войди в аккаунт, чтобы публиковать их в комнаты, собирать реакции и не потерять архив при смене телефона.",
                        action = "Войти в аккаунт",
                        onAction = onSignIn
                    )
                }
                1 -> {
                    MomentoSectionTitle("Комнаты", "Публичные комнаты и поиск по интересам")
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { if (it.length <= 120) searchQuery = it },
                        label = { Text("Поиск комнат") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    InterestChips(selectedInterest, { selectedInterest = it; if (it != null) searchQuery = it else if (searchQuery in interests) searchQuery = "" })
                    if (selectedInterest == null && searchQuery.isBlank()) {
                        Text("Умная лента: комнаты подстраиваются под твои интересы — выбери тег",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    PublicRooms(rooms, loading, unavailable, { retry++ }, { openedRoom = it }, searchQuery.isNotBlank())
                }
                2 -> {
                    MomentoSectionTitle("Подписки")
                    Text("Чтобы подписываться на авторов и комнаты, войди в аккаунт.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Войти в аккаунт") }
                }
                else -> {
                    MomentoSectionTitle("Гостевой профиль")
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var guestStats by remember { mutableStateOf<Pair<Int, Long>?>(null) }
                    LaunchedEffect(Unit) {
                        val accountId = LocalAccountStore.ensure(context)
                        val db = LocalMomentDatabase(context, accountId)
                        guestStats = withContext(Dispatchers.IO) {
                            val moments = db.getMoments()
                            val newest = moments.maxOfOrNull { it.capturedAtMillis } ?: 0L
                            moments.size to newest
                        }
                    }
                    guestStats?.let { (count, newest) ->
                        MomentoInfoCard(
                            title = "Мой гостевой архив",
                            message = "Моментов записано: $count" +
                                (if (newest > 0) "\nПоследняя запись: " + java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date(newest)) else "")
                        )
                    }
                    Text("Ты пользуешься MOMENTO без регистрации: запись и архив работают на устройстве. Аккаунт нужен для публикации, комнат и подписок.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) { Text("Войти в аккаунт") }
                    OutlinedButton(onClick = onLeave, modifier = Modifier.fillMaxWidth()) { Text("Вернуться ко входу") }
                }
            }
        }
    }
}

/** Curated interest tags for room discovery. */
private val interests = momentoInterests

@Composable
private fun InterestChips(selected: String?, onSelect: (String?) -> Unit) = MomentoInterestChips(selected, onSelect)

/** Offline demo rooms shown when no server is connected yet. */
private fun demoRooms(): List<RemoteSpace> = listOf(
    RemoteSpace(id = "demo-1", name = "Утро Москвы", description = "Городские моменты с чашкой кофе — Европа, путешествия", kind = "PUBLIC_LOG", visibility = "PUBLIC", joinPolicy = "OPEN", memberCount = 128, createdAt = "2026-12-01"),
    RemoteSpace(id = "demo-2", name = "Спорт каждый день", description = "Маленькие победы: зарядка, зал, бег — спорт", kind = "PUBLIC_LOG", visibility = "PUBLIC", joinPolicy = "OPEN", memberCount = 64, createdAt = "2026-12-05"),
    RemoteSpace(id = "demo-3", name = "Семейный круг", description = "Тёплые секунды с близкими — еда, мир", kind = "PUBLIC_LOG", visibility = "PUBLIC", joinPolicy = "OPEN", memberCount = 12, createdAt = "2026-12-10"),
    RemoteSpace(id = "demo-4", name = "Крипта в обед", description = "Рынок глазами тех, кто в нём живёт — бизнес, крипта", kind = "PUBLIC_LOG", visibility = "PUBLIC", joinPolicy = "OPEN", memberCount = 256, createdAt = "2026-12-12"),
    RemoteSpace(id = "demo-5", name = "Дача и огород", description = "От рассады до урожая, по 5 секунд — музыка, кино", kind = "PUBLIC_LOG", visibility = "PUBLIC", joinPolicy = "OPEN", memberCount = 89, createdAt = "2026-12-15")
)

@Composable
private fun ColumnScope.PublicRooms(
    rooms: List<RemoteSpace>, loading: Boolean, unavailable: Boolean,
    onRetry: () -> Unit, onOpen: (String) -> Unit, isSearching: Boolean
) {
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (unavailable) {
        MomentoStatePanel(
            "Публичные влоги пока недоступны",
            if (BuildConfig.MOMENTO_API_CONFIGURED)
                "Не удалось связаться с сервером. Проверь интернет и попробуй ещё раз."
            else "Сервер MOMENTO пока не подключён к этой сборке. Гостевой интерфейс доступен офлайн.",
            "Повторить", onRetry, isError = BuildConfig.MOMENTO_API_CONFIGURED
        )
    } else if (!loading && rooms.isEmpty()) {
        MomentoStatePanel(
            if (isSearching) "Ничего не найдено" else "Пока нет открытых влогов",
            if (isSearching) "Попробуй другое название или тему." else "Когда появятся опубликованные комнаты, они будут здесь."
        )
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(rooms, key = { it.id }) { room ->
            MomentoRoomTile(
                title = room.name, description = room.description,
                metadata = "Открытая комната · Смотреть влог", onClick = { onOpen(room.id) }
            )
        }
    }
}
