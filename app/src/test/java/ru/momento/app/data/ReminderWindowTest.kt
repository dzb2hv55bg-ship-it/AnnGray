package ru.momento.app.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReminderWindowTest {
    private val date = LocalDate.of(2026, 12, 28)
    @Test fun quietEndIsExclusiveAndEqualBoundsDisableSilence() {
        val hourly = RoomReminderRules.Settings(-1, 360, 1320, 45, 1260, 480)
        assertEquals((480..1200 step 60).toList(), RoomReminderRules.slots("a", date, hourly))
        assertEquals(16, RoomReminderRules.slots("a", date, hourly.copy(quietFromMinute = 480)).size)
    }
    @Test fun exactFitWithMinimumGap() {
        val settings = RoomReminderRules.Settings(3, 720, 1081, 180)
        assertEquals(listOf(720, 900, 1080), RoomReminderRules.slots("a", date, settings))
    }
}
