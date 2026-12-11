package ru.momento.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Local-only calendar. Server-side history is not silently mixed into this view. */
private enum class LifePeriod(val title: String) { WEEK("Неделя"), MONTH("Месяц"), ALL("Всё время") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LifeCalendarScreen(moments: List<LocalMoment>) {
    var period by rememberSaveable { mutableStateOf(LifePeriod.MONTH) }
    var selectedDay by rememberSaveable { mutableStateOf<String?>(null) }
    val daysScroll = rememberLazyListState()
    val start = remember(period) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            when (period) {
                LifePeriod.WEEK -> add(Calendar.DAY_OF_YEAR, -6)
                LifePeriod.MONTH -> set(Calendar.DAY_OF_MONTH, 1)
                LifePeriod.ALL -> setTimeInMillis(0L)
            }
        }.timeInMillis
    }
    val dayFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT) }
    val displayFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale("ru")) }
    val groups = remember(moments.toList(), period) {
        moments.filter { it.capturedAtMillis >= start && it.capturedAtMillis <= System.currentTimeMillis() }
            .groupBy { dayFormatter.format(Date(it.capturedAtMillis)) }
            .toSortedMap(reverseOrder())
    }
    val openDay = selectedDay
    if (openDay != null) {
        val clips = groups[openDay].orEmpty()
        BackHandler { selectedDay = null }
        MomentPlaylistPlayer(
            playlistId = openDay,
            title = dayFormatter.parse(openDay)?.let(displayFormatter::format) ?: openDay,
            moments = clips,
            onBack = { selectedDay = null }
        )
        return
    }
    LazyColumn(
        state = daysScroll,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Календарь жизни", Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall)
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LifePeriod.entries.forEach { option ->
                    FilterChip(selected = period == option, onClick = { period = option }, label = { Text(option.title) })
                }
            }
        }
        item {
            Text("Моментов: ${groups.values.sumOf { it.size }}", style = MaterialTheme.typography.labelLarge)
        }
        if (groups.isEmpty()) {
            item {
                MomentoStatePanel(
                    "В выбранном периоде пока нет моментов",
                    "Сохранённые на устройстве видео появятся здесь по датам."
                )
            }
        }
        items(groups.entries.toList(), key = { it.key }) { (day, clips) ->
            val date = dayFormatter.parse(day)?.let(displayFormatter::format) ?: day
            Card(
                onClick = { selectedDay = day },
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius)
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(10.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(date, style = MaterialTheme.typography.titleMedium)
                        Text("Видео: ${clips.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Смотреть день", Modifier.widthIn(max = 86.dp),
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
