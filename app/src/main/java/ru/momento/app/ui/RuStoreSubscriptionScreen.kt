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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.momento.app.BuildConfig
import ru.momento.app.network.MomentoApiClient
import ru.rustore.sdk.pay.RuStorePayClient
import ru.rustore.sdk.pay.model.ProductPurchaseParams
import ru.rustore.sdk.pay.model.AcknowledgementState
import ru.rustore.sdk.pay.model.AppUserId
import ru.rustore.sdk.pay.model.ProductId
import ru.rustore.sdk.pay.model.SubscriptionPurchase

private data class MomentoPlan(
    val tier: String,
    val title: String,
    val productId: String,
    val highlights: List<String>
)

@Composable
fun RuStoreSubscriptionScreen(
    accessToken: String,
    accountId: String,
    api: MomentoApiClient,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var currentTier by remember { mutableStateOf("") }
    var expiresAt by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var purchasing by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var productPrices by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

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

    LaunchedEffect(accessToken) {
        if (accessToken.isBlank()) {
            loading = false
            currentTier = ""
            return@LaunchedEffect
        }
        loading = true
        try {
            val entitlement = api.getMyEntitlement(accessToken)
            currentTier = entitlement.optString("tier", "FREE")
            expiresAt = entitlement.optString("expiresAt")
            if (BuildConfig.RUSTORE_CONFIGURED) {
                val productIds = plans.map { it.productId }.filter { it.isNotBlank() }.map { ProductId(it) }
                if (productIds.isNotEmpty()) {
                    RuStorePayClient.instance.getProductInteractor().getProducts(productsId = productIds)
                        .addOnSuccessListener { products -> productPrices = products.associate { it.productId.value to it.amountLabel.value } }
                }
            }
            error = null
        } catch (failure: Exception) {
            error = failure.message ?: "Не удалось загрузить текущий тариф"
        } finally { loading = false }
    }

    fun restorePurchases() {
        if (purchasing != null || !BuildConfig.RUSTORE_CONFIGURED) return
        purchasing = "RESTORE"
        error = null
        message = null
        RuStorePayClient.instance.getPurchaseInteractor().getPurchases()
            .addOnSuccessListener { purchases ->
                val validProducts = plans.map { it.productId }.filter { it.isNotBlank() }.toSet()
                val subscription = purchases.filterIsInstance<SubscriptionPurchase>()
                    .filter { it.productId.value in validProducts && it.status.name == "ACTIVE" }
                    .maxByOrNull { it.expirationDate?.time ?: 0L }
                if (subscription == null) {
                    purchasing = null
                    message = "Активных покупок MOMENTO в RuStore не найдено."
                } else {
                    scope.launch {
                        try {
                            api.validateRustoreSubscription(accessToken, subscription.productId.value, subscription.purchaseId.value)
                            val entitlement = api.getMyEntitlement(accessToken)
                            currentTier = entitlement.optString("tier", "FREE")
                            expiresAt = entitlement.optString("expiresAt")
                            RuStorePayClient.instance.getPurchaseInteractor().updateAcknowledgementState(
                                purchaseId = subscription.purchaseId,
                                state = AcknowledgementState.ACKNOWLEDGED,
                                developerPayload = null
                            ).addOnFailureListener { }
                            message = "Подписка восстановлена и повторно проверена сервером."
                        } catch (failure: Exception) {
                            error = failure.message ?: "Не удалось восстановить подписку через сервер"
                        } finally { purchasing = null }
                    }
                }
            }
            .addOnFailureListener { failure ->
                purchasing = null
                error = failure.message ?: "RuStore не смог получить список покупок"
            }
    }

    fun startPurchase(plan: MomentoPlan) {
        if (!BuildConfig.RUSTORE_CONFIGURED || purchasing != null || plan.productId.isBlank()) return
        purchasing = plan.tier
        error = null
        message = null
        val params = ProductPurchaseParams(
            productId = ProductId(plan.productId),
            quantity = null,
            orderId = null,
            developerPayload = null,
            appUserId = AppUserId(accountId),
            appUserEmail = null
        )
        RuStorePayClient.instance.getPurchaseInteractor()
            .purchase(params = params)
            .addOnSuccessListener { result ->
                if (result.productType.name != "SUBSCRIPTION") {
                    purchasing = null
                    error = "В RuStore Console для этого товара выбран неверный тип. Нужна подписка."
                } else {
                    scope.launch {
                        try {
                            api.validateRustoreSubscription(accessToken, result.productId.value, result.purchaseId.value)
                            val entitlement = api.getMyEntitlement(accessToken)
                            currentTier = entitlement.optString("tier", "FREE")
                            expiresAt = entitlement.optString("expiresAt")
                            RuStorePayClient.instance.getPurchaseInteractor().updateAcknowledgementState(
                                purchaseId = result.purchaseId,
                                state = AcknowledgementState.ACKNOWLEDGED,
                                developerPayload = null
                            ).addOnFailureListener { }
                            message = "Покупка проверена сервером. Тариф активирован."
                        } catch (failure: Exception) {
                            error = failure.message ?: "Платёж прошёл, но серверная проверка не завершилась. Повтори восстановление позже."
                        } finally { purchasing = null }
                    }
                }
            }
            .addOnFailureListener { failure ->
                purchasing = null
                error = failure.message ?: "Не удалось завершить оплату"
            }
    }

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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Текущий тариф", style = MaterialTheme.typography.titleSmall)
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
