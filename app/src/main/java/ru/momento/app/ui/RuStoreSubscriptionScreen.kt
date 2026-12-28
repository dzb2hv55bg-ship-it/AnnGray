package ru.momento.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.momento.app.BuildConfig
import ru.momento.app.network.MomentoApiClient
internal data class MomentoPlan(
    val tier: String,
    val title: String,
    val productId: String,
    val highlights: List<String>
)

internal abstract class SubscriptionState {
    var currentTier by mutableStateOf("")
    var expiresAt by mutableStateOf("")
    var loading by mutableStateOf(false)
    var purchasing by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var productPrices by mutableStateOf<Map<String, String>>(emptyMap())

    abstract fun restorePurchases()
    abstract fun startPurchase(plan: MomentoPlan)
}

@Composable
fun RuStoreSubscriptionScreen(
    accessToken: String,
    accountId: String,
    api: MomentoApiClient,
    onBack: () -> Unit
) {
    val plans = remember {
        listOf(
            MomentoPlan("PLUS", "Plus", BuildConfig.RUSTORE_PRODUCT_PLUS_ID,
                listOf("Видео до 5 секунд", "25 ГБ облака", "5 кастомных эмодзи", "Расширенные стили фильмов", "1 ГБ офлайн-кеша")),
            MomentoPlan("PRO", "Pro", BuildConfig.RUSTORE_PRODUCT_PRO_ID,
                listOf("Видео до 7 секунд", "100 ГБ облака", "10 кастомных эмодзи", "50 отложенных публикаций", "Full HD экспорт", "Семейный план как отдельная опция")),
            MomentoPlan("PRO_MAX", "Pro Max", BuildConfig.RUSTORE_PRODUCT_PRO_MAX_ID,
                listOf("Видео до 10 секунд", "500 ГБ облака", "25 кастомных эмодзи", "200 отложенных публикаций", "5 мест в семейном плане", "Полный архив и максимальное качество"))
        )
    }

    val state = rememberSubscriptionState(accessToken, accountId, api, plans)
    with(state) {
        SubscriptionContent(accessToken, plans, onBack)
    }
}

@Composable
private fun SubscriptionState.SubscriptionContent(
    accessToken: String,
    plans: List<MomentoPlan>,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onBack) { Text("Назад в профиль") }
                JournalHeading("RuStore", "Подписки MOMENTO", "Тариф и возможности аккаунта")
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OrbitMenuHeading("Текущий тариф")
                        Text(currentTier.replace('_', ' ').ifBlank { if (accessToken.isBlank()) "Войди для проверки" else "Проверяем тариф" }, style = MaterialTheme.typography.headlineSmall)
                        if (expiresAt.isNotBlank()) Text("Действует до: $expiresAt", style = MaterialTheme.typography.bodySmall)
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = BuildConfig.RUSTORE_CONFIGURED && accessToken.isNotBlank() && purchasing == null, onClick = { restorePurchases() }, modifier = Modifier.fillMaxWidth()) { Text(if (purchasing == "RESTORE") "Проверяю покупки…" else "Восстановить покупки") }
                if (!BuildConfig.RUSTORE_CONFIGURED) {
                    Text(
                        "В этой версии можно сравнить тарифы. Покупки через RuStore недоступны.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        items(plans, key = { it.tier }) { plan ->
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor =
                    if (currentTier == plan.tier) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(plan.title, style = MaterialTheme.typography.titleLarge)
                        if (currentTier == plan.tier) Text("Активен", color = MaterialTheme.colorScheme.primary)
                    }
                    plan.highlights.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                    productPrices[plan.productId]?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) }
                    Button(
                        enabled = BuildConfig.RUSTORE_CONFIGURED && accessToken.isNotBlank() &&
                            purchasing == null && currentTier != plan.tier,
                        onClick = { startPurchase(plan) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (purchasing == plan.tier) "Открываю оплату…" else "Оформить в RuStore")
                    }
                }
            }
        }
    }
}
