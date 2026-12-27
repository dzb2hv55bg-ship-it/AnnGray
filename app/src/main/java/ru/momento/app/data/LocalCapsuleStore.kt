package ru.momento.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Local time capsules: a moment sealed until the open date. No server needed. */
class LocalCapsuleStore(guest: Boolean = false) {
    private val preferenceName = if (guest) "momento_guest_capsules" else "momento_local_capsules"

    data class Capsule(val id: String, val momentId: String, val title: String,
                       val createdAt: Long, val openAt: Long, val opened: Boolean)

    private fun prefs(context: Context) = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)

    fun list(context: Context): List<Capsule> {
        val arr = runCatching { JSONArray(prefs(context).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Capsule(o.getString("id"), o.getString("momentId"), o.optString("title", "Капсула"),
                o.getLong("createdAt"), o.getLong("openAt"), o.optBoolean("opened", false))
        }.sortedBy { it.openAt }
    }

    fun create(context: Context, momentId: String, title: String, openAt: Long): Capsule {
        val capsule = Capsule("cap_${System.currentTimeMillis()}", momentId, title, System.currentTimeMillis(), openAt, false)
        val arr = runCatching { JSONArray(prefs(context).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        arr.put(JSONObject().put("id", capsule.id).put("momentId", momentId).put("title", title)
            .put("createdAt", capsule.createdAt).put("openAt", openAt))
        prefs(context).edit().putString("capsules", arr.toString()).commit()
        return capsule
    }

    fun markOpened(context: Context, id: String) {
        val arr = runCatching { JSONArray(prefs(context).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("id") == id) { o.put("opened", true); arr.put(i, o) }
        }
        prefs(context).edit().putString("capsules", arr.toString()).commit()
    }

    fun delete(context: Context, id: String) {
        val arr = runCatching { JSONArray(prefs(context).getString("capsules", "[]")) }.getOrDefault(JSONArray())
        val kept = JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("id") != id) kept.put(arr.getJSONObject(i))
        prefs(context).edit().putString("capsules", kept.toString()).commit()
    }

    fun momentFile(momentPath: String?): File? = momentPath?.let { File(it) }?.takeIf { it.isFile }
}
