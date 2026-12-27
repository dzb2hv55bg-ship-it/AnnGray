package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    onOpen: (String) -> Unit
) {
    var selectedInterest by rememberSaveable { mutableStateOf<String?>(null) }
    val interest = selectedInterest
    val currentRoom = rooms.firstOrNull { it.id == activeRoomId }
    val matchingRooms = if (interest == null) emptyList() else rooms.filter {
        it.topic.equals(interest, ignoreCase = true) ||
            it.description.contains(interest, ignoreCase = true) ||
            it.name.contains(interest, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(MomentoTokens.sectionGap)
    ) {
        item(key = "record") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(MomentoTokens.cardRadius),
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    Modifier.padding(MomentoTokens.screenPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MomentoSectionTitle(
                            title = "Комнаты",
                            subtitle = currentRoom?.let { "Запись в комнату «${it.name}»" }
                                ?: "Выбери комнату в камере"
                        )
                        TextButton(onClick = onRecord) { Text("Записать момент") }
                    }
                    val colors = MaterialTheme.colorScheme
                    Surface(Modifier.size(78.dp), shape = CircleShape, color = colors.primaryContainer) {
                        IconButton(onClick = onRecord) {
                            TactileDisc(colors.primary, Modifier.size(58.dp)) {
                                Icon(Icons.Default.Videocam, contentDescription = "Открыть камеру",
                                    tint = colors.onPrimary)
                            }
                        }
                    }
                }
            }
        }
        item(key = "room-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(MomentoTokens.contentGap)) {
                MomentoSectionTitle("Твои комнаты")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MomentoTokens.contentGap)) {
                    OutlinedButton(onClick = onCreate, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Создать комнату")
                    }
                    if (rooms.isNotEmpty()) {
                        TextButton(onClick = onMine, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Мои комнаты")
                        }
                    }
                }
            }
        }
        if (rooms.isEmpty()) {
            item(key = "no-rooms") {
                Text("Комнат пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            item(key = "room-carousel") { RoomCarousel(rooms, activeRoomId, onOpen) }
            item(key = "interests") {
                Column(verticalArrangement = Arrangement.spacedBy(MomentoTokens.contentGap)) {
                    MomentoSectionTitle("По интересам")
                    MomentoInterestChips(interest) { selectedInterest = it }
                    if (interest != null && matchingRooms.isEmpty()) {
                        Text("Нет комнат по теме «$interest»", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(matchingRooms, key = { "interest-${it.id}" }) { room ->
                MomentoRoomTile(
                    title = room.name,
                    description = room.description,
                    metadata = room.topic,
                    iconEmoji = room.iconEmoji,
                    onClick = { onOpen(room.id) }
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
