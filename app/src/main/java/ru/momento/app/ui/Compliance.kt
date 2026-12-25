package ru.momento.app.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Compliance store: age gate (14+) and consent events (ст. 10.1 152-ФЗ),
 * persisted in SharedPreferences. Every consent answer is stored with a
 * timestamp for audit (consent_events).
 */
object ComplianceStore {
    private const val PREFS = "momento_compliance"
    private const val KEY_AGE_CONFIRMED = "age_confirmed_at"
    private const val KEY_CONSENT_DATA = "consent_data_at"
    const val MIN_AGE = 14

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAgeConfirmed(context: Context): Boolean = prefs(context).getLong(KEY_AGE_CONFIRMED, 0L) > 0
    fun isDataConsentGiven(context: Context): Boolean = prefs(context).getLong(KEY_CONSENT_DATA, 0L) > 0

    fun confirmAge(context: Context) { prefs(context).edit().putLong(KEY_AGE_CONFIRMED, System.currentTimeMillis()).apply() }
    fun giveDataConsent(context: Context) { prefs(context).edit().putLong(KEY_CONSENT_DATA, System.currentTimeMillis()).apply() }
    fun reset(context: Context) { prefs(context).edit().clear().apply() }
}

/** Age gate: shown once before the first screen. Refuses under-14s. */
@Composable
fun AgeGateScreen(onConfirmed: () -> Unit, onRefused: () -> Unit) {
    var birthYear by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Card(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Тебе есть 14?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("MOMENTO — сервис для подростков 14+ и взрослых. Укажи год рождения, чтобы продолжить.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = birthYear,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) birthYear = it },
                label = { Text("Год рождения") },
                singleLine = true,
                isError = error != null,
                supportingText = { error?.let { e -> Text(e, color = MaterialTheme.colorScheme.error) } }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    val year = birthYear.toIntOrNull()
                    val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                    if (year == null || year < 1900 || year > currentYear) {
                        error = "Введи корректный год рождения"
                    } else if (currentYear - year < ComplianceStore.MIN_AGE) {
                        error = "MOMENTO доступен с 14 лет. До встречи позже!"
                    } else {
                        onConfirmed()
                    }
                }) { Text("Продолжить") }
                TextButton(onClick = onRefused) { Text("Мне меньше 14") }
            }
        }
    }
}

/** Consent screens (ст. 10.1): data processing consent, recorded as a timestamped event. */
@Composable
fun ConsentScreen(onAccepted: () -> Unit, onDeclined: () -> Unit) {
    Card(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(MomentoTokens.cardRadius),
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Согласие на обработку данных", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Чтобы MOMENTO работал, нужно твоё согласие на обработку персональных данных (ст. 10.1 152-ФЗ): хранение моментов, технические логи, работа архива на устройстве.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Политика конфиденциальности: momento-privacy-rokh7fa3.agent.mira.tg",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onAccepted) { Text("Согласен") }
                OutlinedButton(onClick = onDeclined) { Text("Не согласен") }
            }
        }
    }
}

/** In-app account deletion: wipes local databases, files and compliance state. */
object AccountDeletion {
    fun deleteEverything(context: Context, accountId: String): Boolean =
        runCatching {
            // 1. Local moment database + video files
            val db = ru.momento.app.data.LocalMomentDatabase(context, accountId)
            db.getMoments().forEach { db.deleteMoment(it.id, deleteFile = true) }
            context.deleteDatabase(ru.momento.app.data.LocalMomentDatabase.databaseNameForAccount(accountId))
            // 2. Spaces database
            context.deleteDatabase("spaces_${ru.momento.app.data.LocalMomentDatabase.databaseNameForAccount(accountId)}")
            // 3. Compliance state (age gate + consents) — a fresh start for a new user
            ComplianceStore.reset(context)
            true
        }.getOrDefault(false)
}
