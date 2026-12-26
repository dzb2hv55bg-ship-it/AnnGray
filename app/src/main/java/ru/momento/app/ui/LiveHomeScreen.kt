package ru.momento.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalSpace

/** Rooms-first home with a quick camera action; local drafts are never presented as published content. */
@Composable
fun LiveHomeScreen(
    rooms: List<LocalSpace>,
    activeRoomId: String?,
    onRecord: () -> Unit,
    onCreate: () -> Unit,
    onMine: () -> Unit,
    onOpen: (String) -> Unit,
    onRefresh: () -> Unit = {}
) {
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = false,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Комнаты", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Живые мини-влоги, истории и события", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                MomentoPulsingRecordButton(isRecording = false, onClick = onRecord)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Записать момент", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Короткий видеомомент — и воспоминание сохранено", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            val current = rooms.firstOrNull { it.id == activeRoomId }
            Text("Комната для записи: ${current?.name ?: "выбери в камере"}", style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCreate, shape = RoundedCornerShape(50)) { Text("＋ Создать комнату") }
                OutlinedButton(onClick = onMine, shape = RoundedCornerShape(50)) { Text("Мои комнаты") }
            }
        }
        item {
            var selectedInterest by rememberSaveable { mutableStateOf<String?>(null) }
            Text("По интересам", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            MomentoInterestChips(selectedInterest) { selectedInterest = it }
            val filtered = selectedInterest?.let { tag ->
                rooms.filter { it.topic.equals(tag, true) || it.description.contains(tag, true) || it.name.contains(tag, true) }
            }
            if (selectedInterest != null) {
                if (filtered.isNullOrEmpty()) {
                    Text("Нет комнат по тегу «$selectedInterest». Создай первую!",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    filtered.forEach { room ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { onOpen(room.id) }, shape = RoundedCornerShape(20.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(room.name, style = MaterialTheme.typography.titleMedium)
                                Text("Тег: ${room.topic}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item { Text("Твои комнаты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (rooms.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rooms, key = { it.id }) { room ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.clickable { onOpen(room.id) }) {
                        MomentoStoryRing(active = room.id == activeRoomId) {
                            Box(Modifier.size(64.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center) {
                                Text(room.iconEmoji.ifBlank { room.name.take(1).uppercase() }, style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Text(room.name.take(10), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (rooms.isEmpty()) item {
            MomentoEmptyState(
                emoji = "🎬",
                title = "Комнат пока нет",
                message = "Создай первую и запиши живой момент.",
                actionLabel = "+ Создать комнату",
                onAction = onCreate
            )
        }
        items(rooms.take(5), key = { it.id }) { room ->
            MomentoRoomTile(
                title = room.name,
                description = room.description,
                metadata = "${room.topic} · ${if (room.visibility == "PUBLIC") "Открытая" else if (room.visibility == "LINK") "По ссылке" else "Личная"}",
                onClick = { onOpen(room.id) },
                footer = if (room.status == "PUBLISHED") "Опубликована" else "Черновик · хранится на устройстве",
                iconEmoji = room.iconEmoji
            )
        }
    }
    }
}

@Composable
fun SubscriptionsPlaceholderScreen() {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Подписки", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Здесь появятся продолжения влогов после подключения сервера и авторизации подписок.")
        Text("Пока публичные комнаты не загружены. Личные комнаты других пользователей недоступны.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
