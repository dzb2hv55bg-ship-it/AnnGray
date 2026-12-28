package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import ru.momento.app.network.MomentoApiClient

private data class SafetyReportRow(
    val id: String,
    val reporter: String,
    val target: String,
    val reason: String,
    val details: String,
    val createdAt: String
)

@Composable
fun SafetyModerationScreen(accessToken: String, api: MomentoApiClient, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<SafetyReportRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var refresh by remember { mutableStateOf(0) }

    LaunchedEffect(accessToken, refresh) {
        loading = true
        error = null
        try {
            val array = api.getSafetyModerationQueue(accessToken).optJSONArray("items")
            reports = (0 until (array?.length() ?: 0)).map { index ->
                val item = array!!.getJSONObject(index)
                val target = when {
                    !item.isNull("target_user_id") -> item.optString("target_user_name").ifBlank { item.optString("target_user_id") }
                    !item.isNull("target_space_id") -> item.optString("target_space_name").ifBlank { item.optString("target_space_id") }
                    else -> item.optString("target_moment_id")
                }
                SafetyReportRow(
                    id = item.getString("id"),
                    reporter = item.optString("reporter_name").ifBlank { "Пользователь" },
                    target = target,
                    reason = item.optString("reason"),
                    details = item.optString("details"),
                    createdAt = item.optString("created_at")
                )
            }
        } catch (failure: Exception) {
            reports = emptyList()
            error = failure.message ?: "Нет доступа к очереди модерации"
        } finally { loading = false }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(MomentoTokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "moderation-status") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text("Назад в профиль") }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    JournalHeading("Безопасность", "Модерация безопасности")
                    Text("Жалоб в очереди · ${reports.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!loading && error == null && reports.isEmpty()) {
                    MomentoEmptyState(emoji = "🛡️", title = "Очередь пуста", message = "Новых жалоб для рассмотрения нет.")
                }
            }
        }
        if (reports.isNotEmpty()) {
            items(reports, key = { it.id }) { report ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(report.reason, style = MaterialTheme.typography.titleMedium)
                        Text("Объект: ${report.target}", style = MaterialTheme.typography.bodyMedium)
                        Text("Отправитель: ${report.reporter}", style = MaterialTheme.typography.bodySmall)
                        if (report.details.isNotBlank()) Text(report.details, style = MaterialTheme.typography.bodyMedium)
                        Text(report.createdAt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(enabled = busyId != report.id, onClick = { confirm = report.id to "DISMISSED" }) { Text("Отклонить") }
                            Button(enabled = busyId != report.id, onClick = { confirm = report.id to "RESOLVED" }) { Text("Решено") }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { (reportId, decision) ->
        AlertDialog(
            icon = { JournalDialogLabel("Решение модератора", true) },
            tonalElevation = 0.dp,
            titleContentColor = androidx.compose.material3.MaterialTheme.colorScheme.error,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { if (busyId == null) confirm = null },
            title = { Text(if (decision == "RESOLVED") "Закрыть жалобу?" else "Отклонить жалобу?") },
            text = { Text("Действие будет записано в журнале модерации.") },
            confirmButton = {
                TextButton(enabled = busyId == null, onClick = {
                    busyId = reportId
                    scope.launch {
                        try {
                            api.reviewSafetyReport(accessToken, reportId, decision)
                            message = if (decision == "RESOLVED") "Жалоба закрыта." else "Жалоба отклонена."
                            confirm = null
                            refresh++
                        } catch (failure: Exception) {
                            error = failure.message ?: "Не удалось обновить жалобу"
                        } finally { busyId = null }
                    }
                }) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(enabled = busyId == null, onClick = { confirm = null }) { Text("Отмена") } }
        )
    }
}
