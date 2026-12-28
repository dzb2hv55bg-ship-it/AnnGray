package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.momento.app.data.LocalMoment
import ru.momento.app.data.RoomMomentLink
import ru.momento.app.network.MomentoApiClient
import ru.momento.app.network.MomentoApiException
import ru.momento.app.network.RemoteRoomFilm
import ru.momento.app.network.RoomFilmClipDraft
import ru.momento.app.network.RoomFilmDraft
import ru.momento.app.network.RemoteMoment
import ru.momento.app.network.TimelineCursor

private val roomFilmStyles = listOf(
    "CINEMATIC" to "Кино",
    "FILM" to "Плёнка",
    "DYNAMIC" to "Динамичный",
    "CALM" to "Спокойный"
)

@Composable
fun RoomFilmDialog(
    accessToken: String,
    roomId: String,
    roomName: String,
    moments: List<LocalMoment>,
    links: List<RoomMomentLink>,
    client: MomentoApiClient,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var film by remember(roomId) { mutableStateOf<RemoteRoomFilm?>(null) }
    var revision by remember(roomId) { mutableStateOf(0) }
    var title by remember(roomId) { mutableStateOf("$roomName — фильм") }
    var style by remember(roomId) { mutableStateOf("CINEMATIC") }
    var musicMode by remember(roomId) { mutableStateOf("AUTO") }
    var musicTrackId by remember(roomId) { mutableStateOf<String?>(null) }
    var clips by remember(roomId) { mutableStateOf<List<RoomFilmClipDraft>>(emptyList()) }
    var loading by remember(roomId) { mutableStateOf(true) }
    var saving by remember(roomId) { mutableStateOf(false) }
    var error by remember(roomId) { mutableStateOf<String?>(null) }
    var revisionConflict by remember(roomId) { mutableStateOf(false) }

    suspend fun reload() {
        loading = true
        try {
            val remote = client.getRoomFilm(accessToken, roomId)
            film = remote
            revision = remote.project?.revision ?: 0
            title = remote.project?.title ?: "$roomName — фильм"
            style = remote.project?.style ?: "CINEMATIC"
            musicMode = remote.project?.musicMode ?: "AUTO"
            musicTrackId = remote.project?.musicTrackId
            clips = if (remote.project != null) {
                remote.clips.map { clip ->
                    RoomFilmClipDraft(clip.momentId,clip.position,clip.trackIndex,clip.trimStartMs,clip.trimEndMs,clip.transitionAfter)
                }.sortedWith(compareBy<RoomFilmClipDraft> { it.trackIndex }.thenBy { it.position })
            } else {
                val remoteMoments = mutableListOf<RemoteMoment>()
                var cursor: TimelineCursor? = null
                do {
                    val page = client.getSpaceTimeline(accessToken,roomId,cursor,50)
                    remoteMoments.addAll(page.items)
                    cursor = page.nextCursor
                } while (cursor != null && remoteMoments.size < 300)
                remoteMoments.sortedBy { it.capturedAt }.take(300).mapIndexed { index,moment ->
                    RoomFilmClipDraft(moment.id,index,0,0,moment.durationMs,"CUT")
                }
            }
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось загрузить общий фильм"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(accessToken,roomId) { reload() }

    AlertDialog(
        icon = { JournalDialogLabel("Монтаж", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismiss,
        title = { Text("Общий фильм комнаты") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall) }
                if (revisionConflict) {
                    Text("Монтаж изменился на другом устройстве или у другого участника. Твоя локальная версия пока сохранена на экране.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        scope.launch {
                            reload()
                            revisionConflict = false
                        }
                    }, enabled = !loading && !saving, modifier = Modifier.fillMaxWidth()) {
                        Text("Загрузить актуальную версию")
                    }
                }
                if (film?.canEdit == false) {
                    Text("У вас есть доступ только к просмотру общего фильма.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.OutlinedTextField(
                    value=title,onValueChange={title=it.take(80)},label={Text("Название фильма")},
                    singleLine=true,enabled=film?.canEdit==true,modifier=Modifier.fillMaxWidth()
                )
                Text("Стиль монтажа",style=MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    roomFilmStyles.forEach { (key,label) ->
                        FilterChip(selected=style==key,onClick={style=key},label={Text(label)},enabled=film?.canEdit==true)
                    }
                }
                Text("Общая шкала времени · ${clips.size} моментов",style=MaterialTheme.typography.titleSmall)
                if (clips.isEmpty()) {
                    Text("Загруженные моменты появятся здесь после синхронизации с сервером.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                clips.forEachIndexed { index,clip ->
                    val local = moments.firstOrNull { it.remoteMomentId == clip.momentId }
                    Row(horizontalArrangement=Arrangement.spacedBy(4.dp),modifier=Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("${index+1}. ${local?.let { java.text.SimpleDateFormat("dd.MM HH:mm",java.util.Locale("ru")).format(java.util.Date(it.capturedAtMillis)) } ?: clip.momentId.take(8)}")
                            Text("${clip.trimStartMs/1000.0}–${clip.trimEndMs/1000.0} сек.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick={
                            if(index>0) clips=clips.toMutableList().also { list ->
                                val item=list.removeAt(index);list.add(index-1,item)
                            }
                        },enabled=film?.canEdit==true&&index>0){Text("↑")}
                        TextButton(onClick={
                            if(index<clips.lastIndex) clips=clips.toMutableList().also { list ->
                                val item=list.removeAt(index);list.add(index+1,item)
                            }
                        },enabled=film?.canEdit==true&&index<clips.lastIndex){Text("↓")}
                    }
                }
                if (film?.canEdit==true) {
                    Text("Музыка: автоматический подбор будет использовать только треки с подтверждённой лицензией.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(1.dp))
            }
        },
        confirmButton = {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                if(film?.canEdit==true) Button(
                    enabled=!loading&&!saving&&clips.isNotEmpty()&&title.trim().isNotEmpty(),
                    onClick={
                        saving=true;error=null
                        scope.launch {
                            try {
                                val ordered=clips.mapIndexed { index,clip -> clip.copy(position=index,trackIndex=0) }
                                val saved=client.saveRoomFilm(accessToken,roomId,RoomFilmDraft(
                                    expectedRevision=revision,title=title.trim(),style=style,musicMode=musicMode,
                                    musicTrackId=musicTrackId,clips=ordered
                                ))
                                film=saved;revision=saved.project?.revision ?: revision
                                clips=saved.clips.map { RoomFilmClipDraft(it.momentId,it.position,it.trackIndex,it.trimStartMs,it.trimEndMs,it.transitionAfter) }
                                error=null
                            } catch(failure:Exception) {
                                revisionConflict = failure is MomentoApiException && failure.errorCode == "FILM_REVISION_CONFLICT"
                                error = if (revisionConflict) "Обнаружен конфликт версий" else failure.message ?: "Не удалось сохранить монтаж"
                            } finally { saving=false }
                        }
                    }
                ){Text(if(saving) "Сохраняю…" else "Сохранить")}
                TextButton(onClick=onDismiss){Text("Готово")}
            }
        }
    )
}
