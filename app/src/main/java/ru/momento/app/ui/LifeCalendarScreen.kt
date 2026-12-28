package ru.momento.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import ru.momento.app.network.MomentoApiClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LifePeriod(val title: String, val apiValue: String) {
    WEEK("Неделя", "week"), MONTH("Месяц", "month"), ALL("Всё время", "all")
}

private data class CalendarDayCounts(val day: String, val localCount: Int, val accountCount: Int)

@Composable
fun LifeCalendarScreen(
    moments: List<LocalMoment>,
    accessToken: String = "",
    api: MomentoApiClient
) {
    var period by remember { mutableStateOf(LifePeriod.MONTH) }
    var remoteCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val dayFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT) }
    val displayFormatter = remember { SimpleDateFormat("dd MMMM yyyy", Locale("ru")) }
    val localCounts = remember(moments.toList(), period) {
        val calendar = java.util.Calendar.getInstance()
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        when (period) {
            LifePeriod.WEEK -> calendar.add(java.util.Calendar.DAY_OF_YEAR, -6)
            LifePeriod.MONTH -> calendar.set(java.util.Calendar.DAY_OF_MONTH, 1)
            LifePeriod.ALL -> calendar.timeInMillis = 0L
        }
        moments.filter { it.capturedAtMillis >= calendar.timeInMillis && it.capturedAtMillis <= System.currentTimeMillis() }
            .groupingBy { dayFormatter.format(Date(it.capturedAtMillis)) }.eachCount()
    }

    LaunchedEffect(accessToken, period) {
        if (accessToken.isBlank()) {
            remoteCounts = emptyMap()
            error = null
            return@LaunchedEffect
        }
        loading = true
        error = null
        try {
            val response = api.getPrivateCalendar(
                accessToken = accessToken,
                period = period.apiValue,
                offsetMinutes = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000
            )
            val days = response.optJSONArray("days")
            remoteCounts = buildMap {
                for (index in 0 until (days?.length() ?: 0)) {
                    val item = days!!.getJSONObject(index)
                    put(item.getString("day"), item.optInt("count", 0))
                }
            }
        } catch (exception: Exception) {
            error = exception.message ?: "Не удалось загрузить календарь аккаунта"
            remoteCounts = emptyMap()
        } finally {
            loading = false
        }
    }

    val calendarDays = remember(localCounts, remoteCounts) {
        (localCounts.keys + remoteCounts.keys).distinct().sortedDescending().map { day ->
            CalendarDayCounts(day, localCounts[day] ?: 0, remoteCounts[day] ?: 0)
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                JournalHeading("Дневник", "Календарь жизни", "Дней с моментами: ${calendarDays.size}")
                Planetarium(SkyScene.MOON, Modifier.fillMaxWidth().height(90.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LifePeriod.entries.forEach { option ->
                        FilterChip(selected = period == option, onClick = { period = option }, label = { Text(option.title) })
                    }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text("Не удалось синхронизировать календарь: $it", color = MaterialTheme.colorScheme.error) }
        if (calendarDays.isEmpty() && !loading) {
            MomentoEmptyState("☀", "В выбранном периоде пока нет моментов", "Выбери другой период или запиши момент")
        } else {
            val peak = calendarDays.maxOfOrNull { maxOf(it.localCount, it.accountCount) }?.coerceAtLeast(1) ?: 1
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(calendarDays, key = { it.day }) { entry ->
                    val date = runCatching { dayFormatter.parse(entry.day) }.getOrNull()
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(date?.let { displayFormatter.format(it) } ?: entry.day, style = MaterialTheme.typography.titleMedium)
                            LinearProgressIndicator(
                                progress = { maxOf(entry.localCount, entry.accountCount).toFloat() / peak },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("На устройстве: ${entry.localCount}")
                            if (accessToken.isNotBlank()) Text("В аккаунте: ${entry.accountCount}")
                        }
                    }
                }
            }
        }
    }
}
