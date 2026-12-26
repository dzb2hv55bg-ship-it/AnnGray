package ru.momento.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureDurationTest {
    @Test
    fun freeCaptureHasARecorderMarginAndKeepsItsUpperLimit() {
        assertEquals(1950L, CaptureDuration.recorderLimit(2000L))
        assertEquals(2000L, CaptureDuration.canonicalDuration(1900L, 2000L))
        assertEquals(2000L, CaptureDuration.canonicalDuration(1999L, 2000L))
        assertEquals(2000L, CaptureDuration.canonicalDuration(2000L, 2000L))
        assertNull(CaptureDuration.canonicalDuration(1899L, 2000L))
        assertNull(CaptureDuration.canonicalDuration(2001L, 2000L))
    }

    @Test
    fun paidCaptureKeepsItsMeasuredDurationAndTierLimit() {
        for (limit in listOf(5000L, 7000L, 10000L)) {
            assertEquals(limit - 50, CaptureDuration.recorderLimit(limit))
            assertEquals(limit - 1, CaptureDuration.canonicalDuration(limit - 1, limit))
            assertNull(CaptureDuration.canonicalDuration(limit + 1, limit))
        }
    }
}
