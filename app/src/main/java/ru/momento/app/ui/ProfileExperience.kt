package ru.momento.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate
import java.time.ZoneId
import ru.momento.app.data.LocalMoment
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

/**
 * Full profile experience: personal stats, streak, privacy, sessions and export.
 * All data is computed locally from the account archive; nothing is uploaded.
 */
@Composable
internal fun ProfileExperience(
    moments: List<LocalMoment>,
    roomCount: Int,
    publicRoomCount: Int,
    accountId: String,
    accessToken: String = "",
    api: ru.momento.app.network.MomentoApiClient,
    heading: @Composable () -> Unit,
    avatarSection: @Composable () -> Unit,
    customEmojiSection: @Composable () -> Unit = {},
    authSection: @Composable () -> Unit,
    reminderCard: @Composable () -> Unit,
    reminderSettings: @Composable () -> Unit = {},
    onOpenSubscriptions: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenModeration: () -> Unit = {},
    onOpenArchive: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenCapsules: () -> Unit,
    onOpenTips: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onRecord: () -> Unit
) {
    val stats = remember(moments) { computeProfileStats(moments) }
    var settingsOpen by androidx.compose.runtime.saveable.rememberSaveable(accountId) { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Box(Modifier.widthIn(max = 222.dp)) { heading() }
                OutlinedButton(onClick = { settingsOpen = !settingsOpen }) {
                    Text(if (settingsOpen) "Скрыть настройки" else "Настройки")
                }
            }
        }
        if (settingsOpen) {
            item { authSection() }
            item { reminderCard() }
            item { reminderSettings() }
            item { MomentoNotificationSettings(androidx.compose.ui.platform.LocalContext.current, accessToken, api) }
        }
        item { MomentoProfileIdentityCard(accountId, accessToken, api) }
        item {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCell("Моментов", stats.totalMoments.toString(), Modifier.weight(1f))
                    StatCell("Комнат", roomCount.toString(), Modifier.weight(1f))
                    StatCell("Дней подряд", stats.streakDays.toString(), Modifier.weight(1f))
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Личный архив" to onOpenArchive, "Календарь жизни" to onOpenCalendar,
                    "Капсулы времени" to onOpenCapsules, "Мои подписки" to onOpenSubscriptions
                ).forEach { (label, action) ->
                    FilledTonalButton(onClick = action, modifier = Modifier.fillMaxWidth()) {
                        Text(label, Modifier.weight(1f))
                        Text("›", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        item { ProfileWeekChart(moments) }
        item { MomentoProfileStatsCard(stats, roomCount, publicRoomCount) }
        item { avatarSection() }
        item { customEmojiSection() }
        item { DayMovieCard(moments, androidx.compose.ui.platform.LocalContext.current) }
        item { WeekMovieCard(moments, androidx.compose.ui.platform.LocalContext.current) }
        item { MomentoYearInMoments(moments = moments) }
        item { MomentoProfileAchievementsCard(stats, roomCount, publicRoomCount) }
        item { MomentoSectionTitle("Мои материалы") }
        item { OutlinedButton(onClick = onOpenPlans, modifier = Modifier.fillMaxWidth()) { Text("Тарифы и возможности Plus / Pro") } }
        item { OutlinedButton(onClick = onOpenTips, modifier = Modifier.fillMaxWidth()) { Text("Советы по съёмке") } }
        item { OutlinedButton(onClick = onOpenChangelog, modifier = Modifier.fillMaxWidth()) { Text("Что изменилось") } }
        item { MomentoReferralCard() }
        item { MomentoSectionTitle("Приватность и данные") }
        item { OutlinedButton(onClick = onOpenModeration, modifier = Modifier.fillMaxWidth()) { Text("Модерация безопасности") } }
        item { MomentoProfilePrivacyCard(publicRoomCount) }
        item { MomentoLegalSection() }
        item { MomentoProfileExportCard(moments, stats) }
        item { MomentoPrimaryAction("Записать личный момент", onClick = onRecord) }
    }
}

@Composable
private fun ProfileWeekChart(moments: List<LocalMoment>) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val days = (6L downTo 0L).map(today::minusDays)
    val snapshot = moments.toList()
    val groups = remember(snapshot, zone) { archiveDays(snapshot, zone) }
    val reduced = carouselMotionReduced()
    val reveal = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(reduced) {
        if (reduced) reveal.snapTo(1f)
        else reveal.animateTo(1f, androidx.compose.animation.core.tween(320))
    }
    val maximum = days.maxOf { groups[it]?.size ?: 0 }.coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Моменты за неделю", style = MaterialTheme.typography.titleMedium)
            if (days.none { it in groups }) {
                Text("За последние семь дней записей нет", color = colors.onSurfaceVariant)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { day ->
                        val count = groups[day]?.size ?: 0
                        Column(
                            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {
                                contentDescription = "${day.dayOfMonth}.${day.monthValue}, записей: $count"
                            },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth(0.65f)
                                    .height(if (count == 0) 3.dp else (12f + count.toFloat() / maximum * 52f).dp)
                                    .graphicsLayer {
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                                        scaleY = if (reduced) 1f else reveal.value
                                    }
                                    .background(if (count == 0) colors.outlineVariant else colors.primary,
                                        RoundedCornerShape(8.dp)))
                            }
                            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

internal data class ProfileStats(
    val totalMoments: Int,
    val streakDays: Int,
    val bestStreakDays: Int,
    val thisWeekMoments: Int,
    val firstMomentEpochDay: Int?,
    val monthMoments: Int = 0,
    val monthActiveDays: Int = 0,
    val monthSeconds: Long = 0L
)

private fun computeProfileStats(moments: List<LocalMoment>): ProfileStats {
    if (moments.isEmpty()) return ProfileStats(0, 0, 0, 0, null, 0, 0, 0)
    val epochDays = moments.map { TimeUnit.MILLISECONDS.toDays(it.capturedAtMillis).toInt() }.sorted()
    val today = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis()).toInt()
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
    // Month stats: clips, active days and total seconds over the last 30 days.
    val monthAgoMillis = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
    val monthMomentsList = moments.filter { it.capturedAtMillis >= monthAgoMillis }
    val monthActiveDays = monthMomentsList.map { TimeUnit.MILLISECONDS.toDays(it.capturedAtMillis) }.toSet().size
    val monthSeconds = monthMomentsList.sumOf { it.durationMillis } / 1000
    return ProfileStats(epochDays.size, streak, best, thisWeek, epochDays.first(),
        monthMomentsList.size, monthActiveDays, monthSeconds)
}

@Composable
private fun MomentoProfileStatsCard(stats: ProfileStats, roomCount: Int, publicRoomCount: Int) {
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Моя статистика", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell("Моментов", stats.totalMoments.toString(), Modifier.weight(1f))
                StatCell("Стрик, дней", stats.streakDays.toString(), Modifier.weight(1f))
                StatCell("За неделю", stats.thisWeekMoments.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell("Комнат", roomCount.toString(), Modifier.weight(1f))
                StatCell("Публичных", publicRoomCount.toString(), Modifier.weight(1f))
                StatCell("Рекорд стрика", stats.bestStreakDays.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell("За месяц", stats.monthMoments.toString(), Modifier.weight(1f))
                StatCell("Дней в месяце", stats.monthActiveDays.toString(), Modifier.weight(1f))
                StatCell("Секунд", stats.monthSeconds.toString(), Modifier.weight(1f))
            }
            if (stats.streakDays > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MomentoStreakBadge(days = stats.streakDays)
                    Text(
                    if (stats.streakDays == 1) "Ты на стрике: 1 день. Не прерывай!"
                    else "Ты на стрике: ${stats.streakDays} дней подряд. Так держать!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                    )
                }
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

/** Local profile identity: display name and bio, stored in app-private preferences. */
internal object ProfileIdentity {
    private const val PREFS = "momento_profile_identity"

    // A separate private preference namespace prevents identities from leaking between accounts.
    private fun preferences(context: android.content.Context, accountId: String) =
        context.getSharedPreferences(
            PREFS + "_" + java.security.MessageDigest.getInstance("SHA-256")
                .digest(accountId.ifBlank { "guest" }.toByteArray())
                .joinToString("") { "%02x".format(it) }.take(24),
            android.content.Context.MODE_PRIVATE
        )

    fun birthDate(context: android.content.Context, accountId: String): String =
        preferences(context, accountId).getString("birthDate", "").orEmpty()

    fun saveBirthDate(context: android.content.Context, accountId: String, value: String) {
        preferences(context, accountId).edit().putString("birthDate", value.ifEmpty { null }).apply()
    }

    fun clear(context: android.content.Context, accountId: String) {
        preferences(context, accountId).edit().clear().apply()
    }

    fun read(context: android.content.Context, accountId: String): Pair<String, String> {
        val p = preferences(context, accountId)
        return p.getString("displayName", "").orEmpty() to p.getString("bio", "").orEmpty()
    }

    fun write(context: android.content.Context, accountId: String, name: String, bio: String) {
        preferences(context, accountId).edit()
            .putString("displayName", name.trim().take(60))
            .putString("bio", bio.trim().take(160))
            .apply()
    }
}

@Composable
internal fun MomentoProfileIdentityCard(
    accountId: String,
    accessToken: String,
    api: ru.momento.app.network.MomentoApiClient
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(accountId) { mutableStateOf(ProfileIdentity.read(context, accountId).first) }
    var bio by remember(accountId) { mutableStateOf(ProfileIdentity.read(context, accountId).second) }
    var visibility by remember(accountId) { mutableStateOf("PUBLIC") }
    var dmPolicy by remember(accountId) { mutableStateOf("EVERYONE") }
    var remoteStats by remember(accountId) { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var editing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(accountId, accessToken) {
        if (accessToken.isBlank()) return@LaunchedEffect
        loading = true
        try {
            val profile = api.getMyProfile(accessToken)
            name = profile.optString("displayName", name)
            bio = profile.optString("bio", bio)
            visibility = profile.optString("profileVisibility", "PUBLIC")
            dmPolicy = profile.optString("dmPolicy", "EVERYONE")
            profile.optJSONObject("stats")?.let { stats -> remoteStats = Triple(stats.optInt("moments"), stats.optInt("rooms"), stats.optInt("subscribers")) }
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось загрузить профиль с сервера"
        } finally { loading = false }
    }

    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.fillMaxWidth().padding(MomentoTokens.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(124.dp).clip(RoundedCornerShape(24.dp)).nightSky(MaterialTheme.colorScheme,3,true),
                contentAlignment = Alignment.Center) {
                Planetarium(SkyScene.SATURN, Modifier.fillMaxSize())
                Text(name.trim().take(1).uppercase().ifEmpty { "✦" }, style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimary)
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!editing) {
                Text(if (name.isBlank()) "Без имени" else name,
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (bio.isNotBlank()) Text(bio, style = MaterialTheme.typography.bodyMedium)
                else Text("Добавь пару слов о себе.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                remoteStats?.let { stats ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Моменты: ${stats.first}", style = MaterialTheme.typography.labelMedium)
                        Text("Комнаты: ${stats.second}", style = MaterialTheme.typography.labelMedium)
                        Text("Подписчики: ${stats.third}", style = MaterialTheme.typography.labelMedium)
                    }
                }
                ProfileBirthDate(accountId)
                if (accessToken.isBlank()) Text("Только на этом устройстве", style = MaterialTheme.typography.bodySmall)
                else Text("Профиль: " + when (visibility) {
                    "PRIVATE" -> "только ты"
                    "FRIENDS" -> "друзья"
                    else -> "публичный"
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { editing = true }) { Text(if (name.isBlank()) "Заполнить профиль" else "Редактировать") }
            } else {
                OutlinedTextField(value = name, onValueChange = { name = it.take(60) },
                    label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bio, onValueChange = { bio = it.take(160) },
                    label = { Text("О себе") }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${bio.length} / 160") })
                if (accessToken.isNotBlank()) {
                    Text("Кто видит профиль", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PUBLIC" to "Все", "FRIENDS" to "Друзья", "PRIVATE" to "Только я").forEach { (key, label) ->
                            FilterChip(selected = visibility == key, onClick = { visibility = key }, label = { Text(label) })
                        }
                    }
                    Text("Кто может написать", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("EVERYONE" to "Все", "FRIENDS" to "Друзья", "NOBODY" to "Никто").forEach { (key, label) ->
                            FilterChip(selected = dmPolicy == key, onClick = { dmPolicy = key }, label = { Text(label) })
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !saving && name.isNotBlank(), onClick = {
                        if (accessToken.isBlank()) {
                            ProfileIdentity.write(context, accountId, name, bio)
                            editing = false
                        } else {
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    api.updateMyProfile(accessToken, name.trim(), bio.trim(), visibility, dmPolicy)
                                    val profile = api.getMyProfile(accessToken)
                                    name = profile.optString("displayName", name)
                                    bio = profile.optString("bio", bio)
                                    visibility = profile.optString("profileVisibility", visibility)
                                    dmPolicy = profile.optString("dmPolicy", dmPolicy)
                                    profile.optJSONObject("stats")?.let { stats -> remoteStats = Triple(stats.optInt("moments"), stats.optInt("rooms"), stats.optInt("subscribers")) }
                                    editing = false
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Не удалось сохранить профиль"
                                } finally { saving = false }
                            }
                        }
                    }) { Text(if (saving) "Сохраняю…" else "Сохранить") }
                    TextButton(enabled = !saving, onClick = {
                        val local = ProfileIdentity.read(context, accountId)
                        name = local.first; bio = local.second; editing = false
                    }) { Text("Отмена") }
                }
            }
        }
    }
}

private data class MomentoProfileAchievement(
    val title: String,
    val description: String,
    val emoji: String,
    val unlocked: Boolean
)

private fun buildProfileAchievements(stats: ProfileStats, roomCount: Int, publicRoomCount: Int): List<MomentoProfileAchievement> = listOf(
    MomentoProfileAchievement("Первый момент", "Сохрани первый момент своей истории.", "🎬", stats.totalMoments >= 1),
    MomentoProfileAchievement("Десять моментов", "Собери небольшую личную коллекцию.", "🔟", stats.totalMoments >= 10),
    MomentoProfileAchievement("Первые сутки", "Записывай моменты три дня подряд.", "🔥", stats.bestStreakDays >= 3),
    MomentoProfileAchievement("Неделя в кадре", "Сохраняй моменты семь дней подряд.", "📅", stats.bestStreakDays >= 7),
    MomentoProfileAchievement("Месяц воспоминаний", "Собери 30 моментов.", "🌟", stats.totalMoments >= 30),
    MomentoProfileAchievement("Создатель комнат", "Создай свою первую комнату.", "🏠", roomCount >= 1),
    MomentoProfileAchievement("Открытый автор", "Опубликуй первую открытую комнату.", "🌍", publicRoomCount >= 1),
    MomentoProfileAchievement("Активная неделя", "Сохрани пять моментов за неделю.", "⚡", stats.thisWeekMoments >= 5)
)

@Composable
private fun MomentoProfileAchievementsCard(stats: ProfileStats, roomCount: Int, publicRoomCount: Int) {
    val achievements = remember(stats, roomCount, publicRoomCount) {
        buildProfileAchievements(stats, roomCount, publicRoomCount)
    }
    val unlocked = achievements.count { it.unlocked }
    Card(shape = RoundedCornerShape(MomentoTokens.cardRadius), modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Достижения", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("Открыто $unlocked из ${achievements.count()}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            achievements.forEach { achievement ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (achievement.unlocked) achievement.emoji else "🔒", style = MaterialTheme.typography.headlineSmall)
                    Column(Modifier.weight(1f)) {
                        Text(achievement.title, style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (achievement.unlocked) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (achievement.unlocked) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(achievement.description, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MomentoYearInMoments(moments: List<LocalMoment>) {
    val yearAgo = remember { System.currentTimeMillis() - 365L * 24 * 60 * 60 * 1000 }
    val yearMoments = remember(moments) { moments.filter { it.capturedAtMillis >= yearAgo } }
    if (yearMoments.isEmpty()) return
    val byMonth = remember(yearMoments) {
        val cal = java.util.Calendar.getInstance()
        yearMoments.groupBy { m ->
            cal.timeInMillis = m.capturedAtMillis
            cal.get(java.util.Calendar.MONTH)
        }.mapValues { it.value.size }
    }
    val maxCount = (byMonth.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val monthNames = listOf("Я", "Ф", "М", "А", "М", "И", "И", "А", "С", "О", "Н", "Д")
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(MomentoTokens.screenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Мой год в моментах", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("${yearMoments.size} моментов за последние 12 месяцев",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom) {
                (0..11).forEach { month ->
                    val count = byMonth[month] ?: 0
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth(0.7f).fillMaxHeight((count.toFloat() / maxCount).coerceIn(0.04f, 1f))
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary))
                        Text(monthNames[month], style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
