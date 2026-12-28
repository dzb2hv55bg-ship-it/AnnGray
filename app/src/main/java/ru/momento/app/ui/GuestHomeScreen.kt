package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.momento.app.BuildConfig
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.RemoteSpace

/** Guest is a UI state, never an implicit account or a substitute for an access token. */
@Composable
internal fun GuestCatalog(search: Boolean, onRestricted: () -> Unit, onRecord: () -> Unit) {
    var rooms by remember { mutableStateOf<List<RemoteSpace>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) } // demo catalog fills in when API is absent
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedInterest by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val api = remember { MomentoApiClient() }
    LaunchedEffect(retry, searchQuery) {
        if (!BuildConfig.MOMENTO_API_CONFIGURED) {
            if (!BuildConfig.DEBUG) {
                rooms = emptyList()
                return@LaunchedEffect
            }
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
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MomentoScreenHeading(if (search) "Поиск" else "Комнаты")
        if (search) {
            OutlinedTextField(
                value = searchQuery, onValueChange = { searchQuery = it.take(120) },
                label = { Text("Название, автор или тема") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            InterestChips(selectedInterest) {
                selectedInterest = it
                if (it != null) searchQuery = it else if (searchQuery in interests) searchQuery = ""
            }
        } else {
            MomentoPrimaryAction("Записать личный момент", onRecord)
        }
        if (!BuildConfig.MOMENTO_API_CONFIGURED) {
            if (BuildConfig.DEBUG) Text("Демо-каталог", style = MaterialTheme.typography.labelLarge)
            else {
                MomentoEmptyState("☁", "Каталог недоступен", "Личные записи доступны в архиве на устройстве")
                return@Column
            }
        }
        PublicRooms(rooms, loading, unavailable, { retry++ }, onRestricted, search)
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
    onRetry: () -> Unit, onOpen: () -> Unit, isSearching: Boolean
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
                metadata = "Для просмотра войди в аккаунт", onClick = onOpen
            )
        }
    }
}
