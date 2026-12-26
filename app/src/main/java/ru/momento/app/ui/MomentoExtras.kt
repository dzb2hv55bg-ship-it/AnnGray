package ru.momento.app.ui

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.unit.dp
import ru.momento.app.data.LocalMoment
import ru.momento.app.network.MomentoApiClient
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Feature set from the competitive report: hourly gentle reminders, quiet hours,
 *  granular notification settings, day/week export in 9:16. */

/**
 * Atomically publishes a completed file on the same filesystem.
 * The previous destination remains intact if the rename itself fails.
 */
internal fun publishMomentoFileAtomically(staged: File, destination: File) {
    require(staged.isFile && staged.length() > 0L) { "Staged media file is missing or empty" }
    val parent = destination.absoluteFile.parentFile
        ?: throw java.io.IOException("Destination directory is unavailable")
    require(staged.absoluteFile.parentFile == parent) { "Staged media must share the destination directory" }
    java.io.RandomAccessFile(staged, "rw").use { it.fd.sync() }
    android.system.Os.rename(staged.absolutePath, destination.absolutePath)
    // Directory fsync is best-effort: some Android filesystems do not support it.
    runCatching {
        val directory = android.system.Os.open(parent.absolutePath, android.system.OsConstants.O_RDONLY, 0)
        try { android.system.Os.fsync(directory) } finally { android.system.Os.close(directory) }
    }
}

object MomentoReminderPrefs {
    private const val PREFS = "momento_reminder_prefs"

    fun hourlyEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("hourly_enabled", false)

    fun setHourlyEnabled(context: Context, enabled: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("hourly_enabled", enabled).apply()

    fun quietFrom(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("quiet_from", 23)

    fun quietTo(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("quiet_to", 8)

    fun setQuietHours(context: Context, from: Int, to: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("quiet_from", from).putInt("quiet_to", to).apply()

    fun isQuietNow(context: Context): Boolean {
        val hour = java.time.LocalTime.now().hour
        val from = quietFrom(context); val to = quietTo(context)
        return if (from <= to) hour in from until to else hour >= from || hour < to
    }
}

/** Gentle hourly nudge: shows a low-importance notification once per hour when enabled
 *  and outside quiet hours. Called from MomentoApplication on an hourly check. */
object MomentoHourlyReminder {
    private const val PREFS = "momento_hourly"
    private const val NOTIF_ID = 84190

    fun maybeNotify(context: Context) {
        if (!MomentoReminderPrefs.hourlyEnabled(context)) return
        if (MomentoReminderPrefs.isQuietNow(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong("last_fire", 0L)
        val now = System.currentTimeMillis()
        if (now - last < 55 * 60 * 1000L) return
        prefs.edit().putLong("last_fire", now).apply()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                "momento_hourly", "Часовые напоминания", android.app.NotificationManager.IMPORTANCE_LOW))
        }
        val open = android.content.Intent(context, ru.momento.app.MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val click = android.app.PendingIntent.getActivity(context, NOTIF_ID, open,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTIF_ID, androidx.core.app.NotificationCompat.Builder(context, "momento_hourly")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Момент часа")
            .setContentText("Один клип — и день не потерян. Стрик продолжает жить.")
            .setContentIntent(click).setAutoCancel(true).build())
    }
}

/** Settings screen: hourly reminders toggle, quiet hours, streak nudge. */
@Composable
fun MomentoNotificationSettings(context: Context, accessToken: String, api: MomentoApiClient) {
    var hourly by remember { mutableStateOf(MomentoReminderPrefs.hourlyEnabled(context)) }
    var quietFrom by remember { mutableStateOf(MomentoReminderPrefs.quietFrom(context)) }
    var quietTo by remember { mutableStateOf(MomentoReminderPrefs.quietTo(context)) }
    var pushEnabled by remember(accessToken) { mutableStateOf(true) }
    var pushSettingsLoading by remember(accessToken) { mutableStateOf(true) }
    var pushSaving by remember { mutableStateOf(false) }
    var pushError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(accessToken) {
        pushSettingsLoading = true
        if (accessToken.isNotBlank()) {
            runCatching { api.getPushSettings(accessToken) }
                .onSuccess { pushEnabled = it }
                .onFailure { pushError = it.message ?: "Не удалось загрузить push-настройки" }
        }
        pushSettingsLoading = false
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Настройки уведомлений", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = pushEnabled,
                enabled = accessToken.isNotBlank() && !pushSettingsLoading && !pushSaving,
                onCheckedChange = { enabled ->
                    pushSaving = true
                    pushError = null
                    scope.launch {
                        try { pushEnabled = api.setPushSettings(accessToken, enabled) }
                        catch (failure: Exception) { pushError = failure.message ?: "Не удалось изменить push-настройки" }
                        finally { pushSaving = false }
                    }
                }
            )
            Column(Modifier.weight(1f)) {
                Text("Push от комнат и авторов")
                Text("Настройка действует для всех устройств аккаунта. Локальные напоминания не отключаются.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (pushSettingsLoading || pushSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
        pushError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (!notificationsAllowed) {
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    context.startActivity(intent)
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Разрешить уведомления MOMENTO") }
        } else {
            Text("Push-уведомления разрешены на устройстве", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = hourly, onCheckedChange = {
                hourly = it; MomentoReminderPrefs.setHourlyEnabled(context, it)
            })
            Text("Часовое напоминание «момент часа»")
        }
        Text("Тихие часы: уведомления не приходят", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = quietFrom.toString(), onValueChange = { it.toIntOrNull()?.let { v -> if (v in 0..23) { quietFrom = v; MomentoReminderPrefs.setQuietHours(context, v, quietTo) } } },
                label = { Text("с (час)") }, modifier = Modifier.width(110.dp))
            OutlinedTextField(value = quietTo.toString(), onValueChange = { it.toIntOrNull()?.let { v -> if (v in 0..23) { quietTo = v; MomentoReminderPrefs.setQuietHours(context, quietFrom, v) } } },
                label = { Text("до (час)") }, modifier = Modifier.width(110.dp))
        }
        Text("Стрик «не пропусти день» считается по дням с хотя бы одним моментом.", style = MaterialTheme.typography.bodySmall)
    }
}

/** Week export: same Transformer pipeline as DayMovieExporter, but over the last 7 days. */
@Composable
fun WeekMovieCard(moments: List<LocalMoment>, context: Context) {
    var exporting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val weekStart = remember {
        LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val weekMoments = remember(moments) { moments.filter { it.capturedAtMillis >= weekStart } }
    if (weekMoments.size < 2) return
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Влог недели", style = MaterialTheme.typography.titleMedium)
        Text("${weekMoments.size} моментов за 7 дней", style = MaterialTheme.typography.bodySmall)
        Button(onClick = {
            if (exporting) return@Button
            exporting = true; error = null; done = false
            scope.launch {
                try {
                    val dir = momentoMovieDirectory(context)
                    DayMovieExporter(context).export(weekMoments, File(dir, "momento_week.mp4"))
                    done = true
                } catch (e: Exception) { error = e.message } finally { exporting = false }
            }
        }) { Text(if (exporting) "Собираю…" else "Собрать влог недели (9:16)") }
        if (done) Text("Влог сохранён в папке MOMENTO на устройстве", style = MaterialTheme.typography.bodySmall)
        error?.let { Text("Ошибка: $it", color = MaterialTheme.colorScheme.error) }
    }
}

// ---------- Filter application via media3 (post-record) ----------
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object MomentoFilterExporter {
    /** Applies a selected filter without blocking a thread while Media3 exports. */
    suspend fun apply(context: Context, input: File, filter: MomentoFilter): File = withContext(Dispatchers.IO) {
        if (filter == MomentoFilter.NONE) return@withContext input
        require(input.isFile && input.length() > 0L) { "Source video is missing or empty" }

        val output = File(input.parentFile, input.nameWithoutExtension + "_f.mp4")
        val staging = File(
            output.parentFile,
            ".${output.nameWithoutExtension}.${java.util.UUID.randomUUID()}.pending.mp4"
        )

        try {
            val effects = androidx.media3.effect.Presentation.createForHeight(1280)
            val rgb: androidx.media3.effect.GlEffect = when (filter) {
                MomentoFilter.WARM -> androidx.media3.effect.RgbAdjustment.Builder()
                    .setRedScale(1.12f).setGreenScale(1.05f).build()
                MomentoFilter.MONO -> androidx.media3.effect.RgbAdjustment.Builder()
                    .setRedScale(0.33f).setGreenScale(0.33f).setBlueScale(0.33f).build()
                MomentoFilter.VINTAGE -> androidx.media3.effect.HslAdjustment.Builder()
                    .adjustSaturation(-30f).build()
                MomentoFilter.NONE -> return@withContext input
            }
            val edited = androidx.media3.transformer.EditedMediaItem.Builder(
                androidx.media3.common.MediaItem.fromUri(android.net.Uri.fromFile(input))
            ).setEffects(
                androidx.media3.transformer.Effects(
                    emptyList<androidx.media3.common.audio.AudioProcessor>(),
                    listOf<androidx.media3.common.Effect>(rgb, effects)
                )
            ).build()
            val composition = androidx.media3.transformer.Composition.Builder(
                androidx.media3.transformer.EditedMediaItemSequence.Builder(listOf(edited)).build()
            ).build()

            // Media3 Transformer is thread-affine: construct, start and cancel it on the main looper.
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                kotlinx.coroutines.withTimeout(120_000L) {
                    kotlinx.coroutines.suspendCancellableCoroutine<Unit> { continuation ->
                        val listener = object : androidx.media3.transformer.Transformer.Listener {
                        override fun onCompleted(
                            composition: androidx.media3.transformer.Composition,
                            exportResult: androidx.media3.transformer.ExportResult
                        ) {
                            if (continuation.isActive) continuation.resumeWith(Result.success(Unit))
                        }

                        override fun onError(
                            composition: androidx.media3.transformer.Composition,
                            exportResult: androidx.media3.transformer.ExportResult,
                            exception: androidx.media3.transformer.ExportException
                        ) {
                            if (continuation.isActive) continuation.resumeWith(Result.failure(exception))
                        }
                    }
                        val transformer = androidx.media3.transformer.Transformer.Builder(context.applicationContext)
                            .build().also { it.addListener(listener) }
                        continuation.invokeOnCancellation {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                runCatching { transformer.cancel() }
                            }
                        }
                        try {
                            transformer.start(composition, staging.absolutePath)
                        } catch (exception: Exception) {
                            if (continuation.isActive) continuation.resumeWith(Result.failure(exception))
                        }
                    }
                }
            }

            if (!staging.isFile || staging.length() == 0L) {
                throw java.io.IOException("Media3 completed without producing a valid video")
            }
            publishMomentoFileAtomically(staging, output)
            output
        } catch (exception: Exception) {
            staging.delete()
            throw exception
        }
    }
}
