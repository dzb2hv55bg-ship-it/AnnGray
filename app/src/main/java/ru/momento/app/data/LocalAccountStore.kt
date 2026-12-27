package ru.momento.app.data

import android.content.Context
import java.util.UUID

/**
 * Device-only local account: lets the app work fully offline before a server exists.
 * The archive is bound to a stable UUID so a future server login can claim/migrate it.
 * Never used as a substitute for a server-verified identity: publishing stays disabled.
 */
object LocalAccountStore {
    private const val PREFS = "momento_local_account"

    fun read(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("accountId", null)?.takeIf { it.isNotBlank() }

    fun displayName(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("displayName", null) ?: "Локальный пользователь"

    /** Creates the account if absent; returns the stable account UUID. */
    fun ensure(context: Context, name: String = "Локальный пользователь"): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getString("accountId", null)
        if (existing != null && existing.isNotBlank()) return existing
        val id = UUID.randomUUID().toString()
        prefs.edit().putString("accountId", id).putString("displayName", name.take(60)).apply()
        return id
    }

    // A guest must never inherit a signed-out user's drafts, archive or profile.
    fun guestId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences("momento_guest", Context.MODE_PRIVATE)
        return prefs.getString("id", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("id", it).apply()
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }
}
