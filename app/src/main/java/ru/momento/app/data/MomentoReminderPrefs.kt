package ru.momento.app.data

import android.content.Context

object MomentoReminderPrefs {
    private const val PREFS = "momento_reminder_prefs"

    fun hourlyEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("hourly_enabled", false)

    fun setHourlyEnabled(context: Context, enabled: Boolean) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("hourly_enabled", enabled).apply().also { RoomAlarmScheduler.reschedule(context) }

    fun quietFrom(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("quiet_from", 23)

    fun quietTo(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("quiet_to", 8)

    fun setQuietHours(context: Context, from: Int, to: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("quiet_from", from).putInt("quiet_to", to).apply().also { RoomAlarmScheduler.reschedule(context) }

}
