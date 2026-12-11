package ru.momento.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Full profile experience: personal stats, streak, privacy, sessions and export.
 * All data is computed locally from the account archive; nothing is uploaded.
 */
@Composable
internal fun ProfileExperience(
    moments: List<LocalMoment>,
    roomCount: Int,
    publicRoomCount: Int,
    heading: @Composable () -> Unit,
    avatarSection: @Composable () -> Unit,
    authSection: @Composable () -> Unit,
    reminderCard: @Composable () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenCapsules: () -> Unit,
    onRecord: () -> Unit
) {
    val stats = remember(moments) { computeProfileStats(moments) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { heading() }
        item { avatarSection() }
        item { MomentoProfileStatsCard(stats, roomCount, publicRoomCount) }
        item { authSection() }
        item { reminderCard() }
        item { MomentoSectionTitle("Мои материалы") }
        item { Button(onClick = onOpenArchive, modifier = Modifier.fillMaxWidth()) { Text("Личный архив моментов") } }
        item { Button(onClick = onOpenCalendar, modifier = Modifier.fillMaxWidth()) { Text("Календарь жизни") } }
        item { Button(onClick = onOpenCapsules, modifier = Modifier.fillMaxWidth()) { Text("Капсулы времени") } }
        item { MomentoSectionTitle("Приватность и данные") }
        item { MomentoProfilePrivacyCard(publicRoomCount) }
        item { MomentoProfileExportCard(moments, stats) }
        item { MomentoPrimaryAction("Записать личный момент", onClick = onRecord) }
    }
}

internal data class ProfileStats(
    val totalMoments: Int,
    val streakDays: Int,
    val bestStreakDays: Int,
    val thisWeekMoments: Int,
    val firstMomentEpochDay: Int?
)

private fun computeProfileStats(moments: List<LocalMoment>): ProfileStats {
    if (moments.isEmpty()) return ProfileStats(0, 0, 0, 0, null)
    val epochDays = moments.map { TimeUnit.MILLISECONDS.toDays(it.capturedAtMillis) }.sorted()
    val today = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis())
    // Streak: consecutive days ending today or yesterday with at least one moment.
    val daySet = epochDays.toSet()
    var streak = 0
    var cursor = today
    if (!daySet.contains(today)) cursor = today - 1
    while (daySet.contains(cursor)) { streak++; cursor-- }
    var best = 0
    var run = 0
    var previous: Int? = null
    for (day in epochDays) {
        run = if (previous != null && day == previous + 1) run + 1 else 1
        if (run > best) best = run
        previous = day
    }
    val weekAgo = today - 6
    val thisWeek = epochDays.count { it >= weekAgo }
    return ProfileStats(epochDays.size, streak, best, thisWeek, epochDays.first())
}

@Composable
private fun MomentoProfileStatsCard(stats: ProfileStats, roomCount: Int, publicRoomCount: Int) {
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Моя статистика", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell("Моментов", stats.totalMoments.toString(), Modifier.weight(1f))
                StatCell("Стрик, дней", stats.streak.toString(), Modifier.weight(1f))
                StatCell("За неделю", stats.thisWeekMoments.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell("Комнат", roomCount.toString(), Modifier.weight(1f))
                StatCell("Публичных", publicRoomCount.toString(), Modifier.weight(1f))
                StatCell("Рекорд стрика", stats.bestStreakDays.toString(), Modifier.weight(1f))
            }
            if (stats.streakDays > 0) {
                Text(
                    if (stats.streakDays == 1) "Ты на стрике: 1 день. Не прерывай!"
                    else "Ты на стрике: ${stats.streakDays} дней подряд. Так держать!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Text("Запиши момент сегодня, чтобы начать стрик.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(16.dp), modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MomentoProfilePrivacyCard(publicRoomCount: Int) {
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Приватность", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("• Личный архив приватный по умолчанию — его видишь только ты.",
                style = MaterialTheme.typography.bodyMedium)
            Text("• Момент попадает в комнату только когда ты сам его туда добавляешь.",
                style = MaterialTheme.typography.bodyMedium)
            Text("• Участие в публичной комнате никогда не раскрывает твой личный архив.",
                style = MaterialTheme.typography.bodyMedium)
            if (publicRoomCount > 0)
                Text("У тебя $publicRoomCount публичных комнат: их моменты видят все участники.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MomentoProfileExportCard(moments: List<LocalMoment>, stats: ProfileStats) {
    val context = LocalContext.current
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Мои данные", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Твой архив хранится на устройстве. Отправь сводку себе, чтобы не потерять историю.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                val summary = buildString {
                    appendLine("MOMENTO — сводка моего архива")
                    appendLine("Всего моментов: ${stats.totalMoments}")
                    appendLine("Текущий стрик: ${stats.streakDays} дн. (рекорд: ${stats.bestStreakDays} дн.)")
                    appendLine("Моментов за последние 7 дней: ${stats.thisWeekMoments}")
                    stats.firstMomentEpochDay?.let {
                        val cal = Calendar.getInstance()
                        cal.clear()
                        cal.set(java.util.Calendar.YEAR, 1970)
                        cal.add(java.util.Calendar.DAY_OF_YEAR, it)
                        appendLine("Первый момент: ${java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale("ru", "RU")).format(cal.time)}")
                    }
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, summary)
                }
                context.startActivity(Intent.createChooser(intent, "Отправить сводку архива"))
            }, enabled = moments.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("Отправить сводку архива")
            }
        }
    }
}
