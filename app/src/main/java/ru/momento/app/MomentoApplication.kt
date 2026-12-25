package ru.momento.app

import android.app.Application
import android.os.Handler
import android.os.Looper
import com.vk.id.VKID

class MomentoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.VK_CLIENT_CONFIGURED) {
            VKID.init(this)
        }
        ru.momento.app.data.PushTokenStore.initFirebase(this)
        // Hourly gentle reminder check (respects quiet hours and once-per-hour cap).
        val handler = Handler(Looper.getMainLooper())
        val check = object : Runnable {
            override fun run() {
                ru.momento.app.ui.MomentoHourlyReminder.maybeNotify(this@MomentoApplication)
                handler.postDelayed(this, 15 * 60 * 1000L)
            }
        }
        handler.postDelayed(check, 60 * 1000L)
    }
}
