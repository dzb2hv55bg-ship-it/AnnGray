package ru.momento.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
            MomentoPrimaryAction("Записать момент", onClick = onRecord)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCreate, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                    Text("Создать комнату")
                }
                OutlinedButton(onClick = onMine, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50)) {
                    Text("Мои комнаты")
                }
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
        if (rooms.isNotEmpty()) item(key = "room-carousel") {
            RoomCarousel(rooms, activeRoomId, onOpen)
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

    }
    }
}

@Composable
fun SubscriptionsPlaceholderScreen() {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Подписки", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Войди в аккаунт, чтобы увидеть подписки на комнаты и авторов.")
    }
}
