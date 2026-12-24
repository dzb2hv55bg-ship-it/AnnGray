package ru.momento.app.ui

import android.content.Intent
import android.net.Uri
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
}

@Composable
internal fun MomentoPrivacyPolicyLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    TextButton(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MomentoLegal.PRIVACY_POLICY_URL)))
            }
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            "Политика конфиденциальности",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun MomentoLegalSection() {
    Column(Modifier.padding(top = 8.dp)) {
        Text("Правовые документы", style = MaterialTheme.typography.titleMedium)
        MomentoPrivacyPolicyLink()
    }
}
