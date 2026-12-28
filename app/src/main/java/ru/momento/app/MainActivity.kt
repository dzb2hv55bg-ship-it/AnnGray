package ru.momento.app

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import ru.rustore.sdk.pay.RuStorePayClient
import ru.momento.app.ui.MomentoApp
import ru.momento.app.ui.theme.MomentoTheme

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (BuildConfig.RUSTORE_CONFIGURED) {
            runCatching { RuStorePayClient.instance.getIntentInteractor().proceedIntent(intent) }
        }
        if (intent.hasExtra("deep_link") || intent.hasExtra("record_room_id") || (intent.data?.scheme == "momento" && intent.data?.host == "invite")) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.RUSTORE_CONFIGURED && savedInstanceState == null) {
            runCatching { RuStorePayClient.instance.getIntentInteractor().proceedIntent(intent) }
        }
        val appearance = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(appearance.getBoolean("dark", true)) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MomentoTheme(darkTheme = dark) {
                MomentoApp(dark) {
                    dark = !dark
                    appearance.edit().putBoolean("dark", dark).apply()
                }
            }
        }
    }
}
