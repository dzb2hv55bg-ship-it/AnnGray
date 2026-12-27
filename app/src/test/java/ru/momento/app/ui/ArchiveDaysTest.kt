package ru.momento.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.momento.app.data.LocalMoment

class ArchiveDaysTest {
    @Test
    fun groupsByLocalMidnightAndPlaysInCaptureOrder() {
        val early = moment("early", "2026-12-24T21:15:00Z")
        val previous = moment("previous", "2026-12-24T20:59:59Z")
        val late = moment("late", "2026-12-25T18:00:00Z")
        val grouped = archiveDays(listOf(late, previous, early), ZoneId.of("Europe/Moscow"))

        assertEquals(listOf(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 24)), grouped.keys.toList())
        assertEquals(listOf(early, late), grouped.values.first())
        assertEquals(listOf(previous), grouped.values.last())
    }

    private fun moment(id: String, utc: String) = LocalMoment(
        id, "/archive/$id.mp4", Instant.parse(utc).toEpochMilli(), 2_000, 1, "LOCAL_ONLY", null, null
    )
}
