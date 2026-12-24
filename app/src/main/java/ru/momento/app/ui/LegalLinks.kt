package ru.momento.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Public legal documents of MOMENTO. Kept in one place so stores and app stay in sync. */
internal object MomentoLegal {
    const val PRIVACY_POLICY_URL = "https://momento-privacy-rokh7fa3.agent.mira.tg"
    const val USER_AGREEMENT_URL = "https://momento-user-agreement-rokh7fa3.agent.mira.tg"
    const val ACCOUNT_DELETION_URL = "https://momento-account-deletion-rokh7fa3.agent.mira.tg"
}

@Composable
private fun MomentoLegalLink(label: String, url: String) {
    val context = LocalContext.current
    TextButton(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun MomentoPrivacyPolicyLink(modifier: Modifier = Modifier) {
    Column(modifier) { MomentoLegalLink("Политика конфиденциальности", MomentoLegal.PRIVACY_POLICY_URL) }
}

@Composable
internal fun MomentoLegalSection() {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Правовые документы", style = MaterialTheme.typography.titleMedium)
        MomentoLegalLink("Политика конфиденциальности", MomentoLegal.PRIVACY_POLICY_URL)
        MomentoLegalLink("Пользовательское соглашение", MomentoLegal.USER_AGREEMENT_URL)
        MomentoLegalLink("Удаление аккаунта и данных", MomentoLegal.ACCOUNT_DELETION_URL)
    }
}
