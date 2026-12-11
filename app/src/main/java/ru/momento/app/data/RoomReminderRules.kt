package ru.momento.app.data

import java.time.LocalDate
import kotlin.random.Random

/** Five stable daily slots, 09:00 inclusive to 21:00 exclusive, separated by >=45 minutes. */
object RoomReminderRules {
    const val COUNT = 5
    const val START_MINUTE = 9 * 60
    const val END_MINUTE = 21 * 60
    const val MIN_GAP = 45

    /** User-tunable settings persisted in momento_account_alarms prefs. */
    data class Settings(val count: Int, val startMinute: Int, val endMinute: Int, val minGap: Int) {
        companion object {
            val DEFAULT = Settings(COUNT, START_MINUTE, END_MINUTE, MIN_GAP)
            fun load(prefs: android.content.SharedPreferences): Settings {
                val count = prefs.getInt("settings_count", COUNT).coerceIn(1, 8)
                val start = prefs.getInt("settings_start", START_MINUTE).coerceIn(5 * 60, 12 * 60)
                val end = prefs.getInt("settings_end", END_MINUTE).coerceIn(18 * 60, 23 * 60)
                val gap = prefs.getInt("settings_gap", MIN_GAP).coerceIn(15, 180)
                return Settings(count, start, end, gap)
            }
        }
    }

    fun slots(accountId: String, date: LocalDate, settings: Settings = Settings.DEFAULT): List<Int> {
        require(accountId.isNotBlank())
        val rng = Random((accountId + date.toString() + settings.hashCode()).hashCode())
        val usable = settings.endMinute - settings.startMinute
        val count = settings.count.coerceAtMost((usable / settings.minGap).coerceAtLeast(1))
        if (count <= 0) return emptyList()
        // Reserve the minimum spacing, then randomly distribute the remaining slack.
        val slack = (usable - 1 - (count - 1) * settings.minGap).coerceAtLeast(0)
        val cuts = List(count) { rng.nextInt(slack + 1) }.sorted()
        return cuts.mapIndexed { index, cut -> settings.startMinute + index * settings.minGap + cut }
    }

    /** Do not make up missed reminders when enabled during the day. */
    fun remaining(slots: List<Int>, nowMinute: Int): List<Int> = slots.filter { it > nowMinute }

    fun valid(slots: List<Int>): Boolean = slots.size == COUNT &&
        slots.distinct().size == COUNT && slots.all { it in START_MINUTE until END_MINUTE } &&
        slots.zipWithNext().all { (a, b) -> b - a >= MIN_GAP }
}
