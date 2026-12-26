package ru.momento.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ru.rustore.sdk.pay.RuStorePayClient
import ru.rustore.sdk.pay.model.theme.SdkTheme
import ru.momento.app.ui.MomentoApp
import ru.momento.app.ui.theme.MomentoTheme

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (BuildConfig.RUSTORE_CONFIGURED) {
            runCatching { RuStorePayClient.instance.getIntentInteractor().proceedIntent(intent, sdkTheme = SdkTheme.LIGHT) }
        }
        if (intent.hasExtra("record_room_id") || (intent.data?.scheme == "momento" && intent.data?.host == "invite")) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.RUSTORE_CONFIGURED && savedInstanceState == null) {
            runCatching { RuStorePayClient.instance.getIntentInteractor().proceedIntent(intent, sdkTheme = SdkTheme.LIGHT) }
        }
        setContent {
            MomentoTheme {
                MomentoApp()
            }
        }
    }
}
