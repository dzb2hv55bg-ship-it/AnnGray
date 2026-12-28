package ru.momento.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ru.momento.app.network.MomentoApiClient

// The offline catalog has no payment credentials, SDK, or purchase capability.
internal fun handlePayment(intent: android.content.Intent) = false

@Composable
internal fun rememberSubscriptionState(
    accessToken: String,
    accountId: String,
    api: MomentoApiClient,
    plans: List<MomentoPlan>
): SubscriptionState = remember {
    object : SubscriptionState() {
        override fun restorePurchases() { message = "Восстановление требует подключения к RuStore." }
        override fun startPurchase(plan: MomentoPlan) { message = "Для покупки ${plan.title} нужен RuStore." }
    }
}
