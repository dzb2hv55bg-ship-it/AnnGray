package ru.momento.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ru.momento.app.network.MomentoApiClient
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.momento.app.BuildConfig
import ru.rustore.sdk.pay.RuStorePayClient
import ru.rustore.sdk.pay.model.ProductPurchaseParams
import ru.rustore.sdk.pay.model.AcknowledgementState
import ru.rustore.sdk.pay.model.AppUserId
import ru.rustore.sdk.pay.model.ProductId
import ru.rustore.sdk.pay.model.SubscriptionPurchase

internal fun handlePayment(intent: android.content.Intent): Boolean {
    RuStorePayClient.instance.getIntentInteractor().proceedIntent(intent)
    return true
}

@Composable
internal fun rememberSubscriptionState(
    accessToken: String,
    accountId: String,
    api: MomentoApiClient,
    plans: List<MomentoPlan>
): SubscriptionState {
    val scope = rememberCoroutineScope()
    val state = remember(accessToken, accountId, api, plans) {
        StoreSubscriptions(accessToken, accountId, api, plans, scope)
    }
    LaunchedEffect(state) { state.load() }
    return state
}

private class StoreSubscriptions(
    val accessToken: String,
    val accountId: String,
    val api: MomentoApiClient,
    val plans: List<MomentoPlan>,
    val scope: CoroutineScope
) : SubscriptionState() {
    suspend fun load() {
        if (accessToken.isBlank()) {
            loading = false
            currentTier = ""
            return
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

    override fun restorePurchases() {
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

    override fun startPurchase(plan: MomentoPlan) {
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
}
