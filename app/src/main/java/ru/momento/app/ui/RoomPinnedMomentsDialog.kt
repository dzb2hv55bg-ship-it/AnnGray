package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.momento.app.data.LocalMoment
import ru.momento.app.data.RoomMomentLink
import ru.momento.app.network.MomentoApiClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RoomPinnedMomentsDialog(
    accessToken: String,
    roomId: String,
    moments: List<LocalMoment>,
    links: List<RoomMomentLink>,
    client: MomentoApiClient,
    onDismiss: () -> Unit
) {
    val scope=rememberCoroutineScope()
    var pinnedIds by remember(roomId) { mutableStateOf<Set<String>>(emptySet()) }
    var canPin by remember(roomId) { mutableStateOf(false) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var error by remember(roomId) { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading=true
        try {
            val result=client.listPinnedRoomMomentIds(accessToken,roomId)
            pinnedIds=result.ids
            canPin=result.canPin
            error=null
        } catch(failure:Exception) {
            error=failure.message ?: "Не удалось загрузить закреплённые моменты"
        } finally { loading=false }
    }

    LaunchedEffect(accessToken,roomId) { reload() }

    AlertDialog(
        icon = { JournalDialogLabel("Подборка комнаты", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest=onDismiss,
        title={Text("Закреплённые моменты")},
        text={
            Column(
                modifier=Modifier.fillMaxWidth().heightIn(max=520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(8.dp)
            ) {
                if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
                if(!canPin) Text("У вас есть доступ только к просмотру закреплений.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                val roomMomentIds=links.map { it.momentId }.toSet()
                val synced=moments.filter { it.id in roomMomentIds && !it.remoteMomentId.isNullOrBlank() }
                if(synced.isEmpty()) Text("После синхронизации моментов здесь можно будет закреплять важные записи.")
                synced.forEach { moment ->
                    val id=moment.remoteMomentId!!
                    Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()) {
                        Checkbox(
                            checked=id in pinnedIds,
                            enabled=canPin&&!loading,
                            onCheckedChange={checked ->
                                scope.launch {
                                    try {
                                        client.setRoomMomentPinned(accessToken,roomId,id,checked)
                                        reload()
                                    } catch(failure:Exception) {
                                        error=failure.message ?: "Не удалось изменить закрепление"
                                    }
                                }
                            }
                        )
                        Text(
                            SimpleDateFormat("dd.MM.yyyy HH:mm",Locale("ru")).format(Date(moment.capturedAtMillis)),
                            style=MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                Text("Закреплено: ${pinnedIds.size}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton={TextButton(onClick=onDismiss){Text("Готово")}}
    )
}
