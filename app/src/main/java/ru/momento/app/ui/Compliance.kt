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

/** First launch only records consent. Birth dates belong to individual profiles. */
object ComplianceStore {
    private const val PREFS = "momento_compliance"
    private const val KEY_CONSENT_DATA = "consent_data_at"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDataConsentGiven(context: Context): Boolean = prefs(context).getLong(KEY_CONSENT_DATA, 0L) > 0

    fun giveDataConsent(context: Context) { prefs(context).edit().putLong(KEY_CONSENT_DATA, System.currentTimeMillis()).apply() }
    fun reset(context: Context) { prefs(context).edit().clear().apply() }
}

@Composable
internal fun ProfileBirthDate(accountId: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var saved by remember(accountId) { mutableStateOf(ProfileIdentity.birthDate(context, accountId)) }
    var editing by remember(accountId) { mutableStateOf(false) }
    TextButton(onClick = { editing = true }) {
        Text(if (saved.isBlank()) "Дата рождения" else "Дата рождения · $saved")
    }
    if (!editing) return
    var input by remember(accountId) { mutableStateOf(saved) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        icon = { JournalDialogLabel("Профиль", false) },
        tonalElevation = 0.dp,
        titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = { editing = false },
        title = { Text("Дата рождения") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Необязательно. Видна только тебе на этом устройстве. Чтобы удалить дату, очисти поле и сохрани.")
                OutlinedTextField(
                    value = input,
                    onValueChange = { value ->
                        if (value.length <= 10 && value.all { it in '0'..'9' || it == '.' }) {
                            input = value
                            error = null
                        }
                    },
                    label = { Text("ДД.ММ.ГГГГ") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = if (input.isEmpty()) null else when (AgeEligibility.evaluate(input, java.time.LocalDate.now())) {
                    AgeEligibility.Result.INVALID_DATE -> "Проверь дату и формат ДД.ММ.ГГГГ"
                    AgeEligibility.Result.UNDERAGE -> "MOMENTO доступен с 13 лет"
                    AgeEligibility.Result.ELIGIBLE -> null
                }
                if (error == null) {
                    ProfileIdentity.saveBirthDate(context, accountId, input)
                    saved = input
                    editing = false
                }
            }) { Text("Сохранить дату") }
        },
        dismissButton = { TextButton(onClick = { editing = false }) { Text("Отмена") } }
    )
}

/** Consent screens (ст. 10.1): data processing consent, recorded as a timestamped event. */
@Composable
fun ConsentScreen(onAccepted: () -> Unit, onDeclined: () -> Unit) {
    FirstRunPanel {
        Text("Согласие на обработку данных", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("Чтобы MOMENTO работал, нужно твоё согласие на обработку персональных данных (ст. 10.1 152-ФЗ): хранение моментов, технические логи, работа архива на устройстве.",
            style = MaterialTheme.typography.bodyMedium)
        Text("Политика конфиденциальности: momento-privacy-rokh7fa3.agent.mira.tg",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onAccepted) { Text("Согласен") }
            OutlinedButton(onClick = onDeclined) { Text("Не согласен") }
        }
    }
}

@Composable
private fun FirstRunPanel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                RoomCoverArtwork(Modifier.fillMaxWidth().height(92.dp)) { Planetarium(SkyScene.MOON, Modifier.fillMaxWidth().height(86.dp)) }
            }
            content()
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
            ProfileIdentity.clear(context, accountId)
            ComplianceStore.reset(context)
            true
        }.getOrDefault(false)
}
