package ru.momento.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalSpace

private val topics = listOf("День", "Путешествие", "Событие", "Семья", "Спорт", "Настроение", "Проект", "Другое")

/** Only locally owned rooms are shown. Never misrepresent them as public server listings. */
@Composable
fun RoomsDiscoveryScreen(rooms: List<LocalSpace>, onCreate: () -> Unit, onMine: () -> Unit, onJoinByCode: (String) -> Unit = {}) {
    var filter by rememberSaveable { mutableStateOf("Для вас") }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Комнаты", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Живые мини-влоги, истории и события", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                Text("＋  Создать комнату")
            }
            Spacer(Modifier.height(8.dp))
            MomentoJoinByCode(onJoin = onJoinByCode)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Для вас", "Новые", "Подписки").forEach { option ->
                    FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
                }
            }
        }
        item {
            val dayOfWeek = java.time.LocalDate.now().dayOfWeek.value
            val challenge = listOf(
                "Момент дня: твоё утро",
                "Момент дня: дорога",
                "Момент дня: еда",
                "Момент дня: работа",
                "Момент дня: движение",
                "Момент дня: близкие",
                "Момент дня: вечер"
            )[dayOfWeek - 1]
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("🔥 Челлендж дня", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(challenge, style = MaterialTheme.typography.bodyLarge)
                    Text("Сними 5 секунд на тему дня и добавь в комнату. Комнаты-участники получают буст в рейтинге.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("Открытые комнаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Публичный каталог появится после подключения сервера. Мы не показываем чужие личные комнаты.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            OutlinedButton(onClick = onMine, modifier = Modifier.fillMaxWidth()) { Text("Открыть мои комнаты (${rooms.size})") }
        }
    }
}

@Composable
fun MyRoomsScreen(rooms: List<LocalSpace>, onCreate: () -> Unit, onOpen: (String) -> Unit,
    engagement: Map<String, Int> = emptyMap(), authorLevel: String = "Новичок", referralBadge: Boolean = false, onRecord: (() -> Unit)? = null
) {
    var filter by rememberSaveable { mutableStateOf("Все") }
    val visible = rooms.filter { filter == "Все" || when (filter) {
        "Черновики" -> it.status == "DRAFT"
        "Личные" -> it.visibility != "PUBLIC"
        else -> it.status == "PUBLISHED"
    } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MomentoScreenHeading("Мои комнаты",
                "Уровень автора: $authorLevel" + (if (referralBadge) " · Реферальный бейдж" else ""))
        }
        if (rooms.isNotEmpty()) item { RoomOrbits(rooms, onOpen) }
        if (onRecord != null) item { MomentoPrimaryAction("Снять момент", onRecord) }
        if (engagement.isNotEmpty()) item {
            Text("Рейтинг комнат по вовлечённости", style = MaterialTheme.typography.titleMedium)
            engagement.entries.sortedByDescending { it.value }.take(5).forEachIndexed { index, (roomId, score) ->
                val room = rooms.firstOrNull { it.id == roomId } ?: return@forEachIndexed
                Text("${index + 1}. ${room.iconEmoji.ifBlank { "🎬" }} ${room.name} — $score очков",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Все", "Черновики", "Личные").forEach { option ->
                    FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
                }
            }
        }
        if (visible.isEmpty()) item {
            SkyPanel(SkyScene.BINARY) {
                Text("Комнат пока нет", style = MaterialTheme.typography.titleLarge)
                Text("Здесь будут твои комнаты и черновики.", style = MaterialTheme.typography.bodyMedium)
                MomentoPrimaryAction("Создать комнату", onCreate)
            }
        }
        items(visible, key = { it.id }) { room -> RoomDraftCard(room, onOpen) }
        if (visible.isNotEmpty()) item { MomentoPrimaryAction("Создать комнату", onCreate) }
    }
}

@Composable
private fun RoomDraftCard(room: LocalSpace, onOpen: (String) -> Unit) {
    MomentoRoomTile(
        title = room.name,
        description = room.description,
        metadata = "${room.topic} · ${if (room.visibility == "PUBLIC") "Открытая" else if (room.visibility == "LINK") "По ссылке" else "Личная"} · ${if (room.status == "DRAFT") "Черновик" else "Сохранена локально"}",
        onClick = { onOpen(room.id) },
        footer = "Хранится на устройстве. Публикация требует подтверждения сервера.",
        iconEmoji = room.iconEmoji
    )
}

@Composable
fun RoomSearchScreen(rooms: List<LocalSpace>, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, rooms) {
        rooms.filter { room -> room.name.contains(query, true) || room.description.contains(query, true) || room.topic.contains(query, true) }
    }
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { MomentoScreenHeading("Поиск", "По твоим комнатам") }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it.take(100) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Название, тема или описание") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                shape = MaterialTheme.shapes.extraLarge
            )
        }
        if (matches.isEmpty()) item {
            SkyPanel(SkyScene.COMPASS) {
                Text(if (query.isBlank()) "Поиск по комнатам" else "Ничего не найдено", style = MaterialTheme.typography.titleLarge)
                Text(if (rooms.isEmpty()) "Здесь можно будет найти свои комнаты." else "Попробуй другое название или тему")
            }
        }
        if (matches.isNotEmpty()) item {
            val first = matches.first()
            Card(onClick = { onOpen(first.id) }, shape = MaterialTheme.shapes.extraLarge) {
                RoomCoverArtwork(Modifier.fillMaxWidth().height(132.dp), first.name.hashCode()) {
                    OrbitCover(first.iconEmoji, first.name)
                }
                Column(Modifier.padding(16.dp)) {
                    Text(first.name, style = MaterialTheme.typography.titleLarge)
                    Text(first.topic + " · " + if (first.status == "PUBLISHED") "Опубликована" else "На устройстве")
                    if (first.description.isNotBlank()) Text(first.description, maxLines = 2)
                }
            }
        }
        items(matches.drop(1), key = { it.id }) { RoomDraftCard(it, onOpen) }
        item { Text("Поиск публичных комнат и авторов требует подключения сервера.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun CreateRoomScreen(onSave: (String, String, String, String, String) -> Unit, onCancel: () -> Unit, onSignIn: (() -> Unit)? = null) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var visibility by rememberSaveable { mutableStateOf("PRIVATE") }
    var topic by rememberSaveable { mutableStateOf("День") }
    var icon by rememberSaveable { mutableStateOf("") }
    val roomIcons = listOf("🎬", "☕️", "🏔", "🎮", "💼", "🍳", "🎸", "🌍", "🐾", "💡", "🔥", "⭐️")
    LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { MomentoScreenHeading("Создать комнату",
            if (onSignIn != null) "Предпросмотр для гостя. Чтобы сохранить комнату, войди в аккаунт." else null) }
        item {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                RoomCoverArtwork(Modifier.fillMaxWidth().height(174.dp), topic.hashCode()) {
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Planetarium(SkyScene.SATURN,Modifier.fillMaxWidth().height(112.dp))
                            if (icon.isNotBlank()) Text(icon,style=MaterialTheme.typography.headlineMedium)
                        }
                        Text(name.ifBlank { topic }, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    }
                }
            }
        }
        item {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) },
                        label = { Text("Название комнаты") }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, shape = MaterialTheme.shapes.medium)
                    OutlinedTextField(value = description, onValueChange = { description = it.take(500) },
                        label = { Text("Описание (необязательно)") }, modifier = Modifier.fillMaxWidth(),
                        minLines = 3, shape = MaterialTheme.shapes.medium)
                }
            }
        }
        item {
            Column {
                MomentoSectionTitle("Видимость")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PRIVATE" to "Личная", "PUBLIC" to "Открытая", "LINK" to "По ссылке").forEach { (value, title) ->
                        FilterChip(selected = visibility == value, onClick = { visibility = value }, label = { Text(title) })
                    }
                }
            }
        }
        item {
            Column {
                MomentoSectionTitle("Тема комнаты")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    topics.forEach { value ->
                        FilterChip(selected = topic == value, onClick = { topic = value }, label = { Text(value) })
                    }
                }
            }
        }
        item {
            Column {
                MomentoSectionTitle("Иконка комнаты")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    roomIcons.forEach { glyph ->
                        FilterChip(selected = icon == glyph, onClick = { icon = if (icon == glyph) "" else glyph },
                            label = { Text(glyph) })
                    }
                }
            }
        }
        if (onSignIn != null) {
            item { MomentoPrimaryAction("Войти для создания комнаты", onSignIn) }
        } else {
            item { MomentoStatePanel("Сначала черновик", when (visibility) { "PRIVATE" -> "Личная комната видна только тебе. Публикация не выполняется автоматически."; "LINK" -> "Совместная комната требует приглашения и серверной проверки доступа."; else -> "Открытая комната станет доступна другим только после отдельной публикации на сервере." }) }
            item { MomentoPrimaryAction("Сохранить черновик", onClick = { onSave(name.trim(), description.trim(), visibility, topic, icon) }, enabled = name.trim().isNotEmpty()) }
        }
        item { OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Отмена") } }
    }
}
