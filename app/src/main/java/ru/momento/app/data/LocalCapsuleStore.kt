package ru.momento.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Local time capsules: a moment sealed until the open date. No server needed. */
object LocalCapsuleStore {
    private const val PREFS = "momento_local_capsules"

    data class Capsule(val id: String, val momentId: String, val title: String,
                       val createdAt: Long, val openAt: Long, val opened: Boolean)

    private fun prefs(context: Context, accountId: String) = context.getSharedPreferences("${PREFS}_${accountId}", Context.MODE_PRIVATE)

    fun list(context: Context, accountId: String): List<Capsule> {
        val arr = runCatching { JSONArray(prefs(context, accountId).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Capsule(o.getString("id"), o.getString("momentId"), o.optString("title", "Капсула"),
                o.getLong("createdAt"), o.getLong("openAt"), o.optBoolean("opened", false))
        }.sortedBy { it.openAt }
    }

    fun create(context: Context, accountId: String, momentId: String, title: String, openAt: Long): Capsule {
        val capsule = Capsule(UUID.randomUUID().toString(), momentId, title, System.currentTimeMillis(), openAt, false)
        val arr = runCatching { JSONArray(prefs(context, accountId).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        arr.put(JSONObject().put("id", capsule.id).put("momentId", momentId).put("title", title)
            .put("createdAt", capsule.createdAt).put("openAt", openAt))
        prefs(context, accountId).edit().putString("capsules", arr.toString()).commit()
        return capsule
    }

    fun markOpened(context: Context, accountId: String, id: String) {
        val arr = runCatching { JSONArray(prefs(context, accountId).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") == id && o.getLong("openAt") <= System.currentTimeMillis()) { o.put("opened", true); arr.put(i, o) }
        }
        prefs(context, accountId).edit().putString("capsules", arr.toString()).commit()
    }

    fun delete(context: Context, accountId: String, id: String) {
        val arr = runCatching { JSONArray(prefs(context, accountId).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        val kept = JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") != id) kept.put(arr.getJSONObject(i))
        prefs(context, accountId).edit().putString("capsules", kept.toString()).commit()
    }

}
