package ru.momento.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import ru.momento.app.BuildConfig
import ru.momento.app.MainActivity
import ru.momento.app.network.MomentoApiClient
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * FCM push service. Firebase is initialized manually from BuildConfig (no google-services.json),
 * so the app builds and runs with pushes disabled until FCM credentials are provided.
 */
class MomentoMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        PushTokenStore.scheduleUpload(applicationContext, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: "MOMENTO"
        val body = message.notification?.body ?: return
        val deepLink = message.data["deep_link"]
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("momento_push", "Обновления комнат", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(this, MainActivity::class.java).apply {
            deepLink?.let { putExtra("record_room_id", it.removePrefix("momento://room/")) }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val click = android.app.PendingIntent.getActivity(this, (deepLink ?: body).hashCode(), open, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        manager.notify((deepLink ?: body).hashCode(), NotificationCompat.Builder(this, "momento_push")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(title).setContentText(body)
            .setContentIntent(click).setAutoCancel(true).build())
    }
}

/** Stores the latest FCM token and uploads it to the server once a session exists. */
object PushTokenStore {
    @Volatile var accessToken: String? = null

    fun initFirebase(context: Context) {
        if (!BuildConfig.FCM_CONFIGURED) return
        runCatching {
            if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
                com.google.firebase.FirebaseApp.initializeApp(context, com.google.firebase.FirebaseOptions.Builder()
                    .setProjectId(BuildConfig.FCM_PROJECT_ID)
                    .setApplicationId(BuildConfig.FCM_APP_ID)
                    .setApiKey(BuildConfig.FCM_API_KEY)
                    .setGcmSenderId(BuildConfig.FCM_SENDER_ID).build())
            }
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> scheduleUpload(context, token) }
        }
    }

    fun scheduleUpload(context: Context, token: String) {
        val prefs = context.getSharedPreferences("momento_push", Context.MODE_PRIVATE)
        prefs.edit().putString("fcm_token", token).putBoolean("needs_upload", true).apply()
        tryUpload(context)
    }

    suspend fun unregister(context: Context, currentAccessToken: String) {
        if (currentAccessToken.isBlank()) return
        val prefs = context.getSharedPreferences("momento_push", Context.MODE_PRIVATE)
        val deviceId = prefs.getString("device_id", null) ?: return
        MomentoApiClient().unregisterPushToken(currentAccessToken, deviceId)
        prefs.edit().putBoolean("needs_upload", true).apply()
        accessToken = null
    }

    fun tryUpload(context: Context) {
        val prefs = context.getSharedPreferences("momento_push", Context.MODE_PRIVATE)
        val token = prefs.getString("fcm_token", null) ?: return
        if (!prefs.getBoolean("needs_upload", false)) return
        val access = accessToken ?: return
        val deviceId = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("device_id", it).apply()
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MomentoApiClient().registerPushToken(access, deviceId, token)
                prefs.edit().putBoolean("needs_upload", false).apply()
            } catch (_: Exception) { /* retried on next app start or new token */ }
        }
    }
}
