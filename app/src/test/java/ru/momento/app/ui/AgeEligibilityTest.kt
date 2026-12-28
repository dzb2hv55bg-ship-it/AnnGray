package ru.momento.app.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.momento.app.ui.AgeEligibility.Result

class AgeEligibilityTest {
    @Test
    fun requiresThirteenthBirthday() {
        val today = LocalDate.of(2026, 12, 27)
        assertEquals(Result.ELIGIBLE, AgeEligibility.evaluate("27.12.2013", today))
        assertEquals(Result.UNDERAGE, AgeEligibility.evaluate("28.12.2013", today))
    }

    @Test
    fun rejectsIncompleteImpossibleAndFutureDates() {
        val today = LocalDate.of(2026, 12, 27)
        for (invalid in listOf("2013", "31.04.2013", "29.02.2013", "01.01.2027")) {
            assertEquals(Result.INVALID_DATE, AgeEligibility.evaluate(invalid, today))
        }
    }

    @Test
    fun leapDayBirthdayFallsOnLastDayOfFebruaryInNonLeapYear() {
        assertEquals(Result.UNDERAGE, AgeEligibility.evaluate("29.02.2012", LocalDate.of(2025, 2, 27)))
        assertEquals(Result.ELIGIBLE, AgeEligibility.evaluate("29.02.2012", LocalDate.of(2025, 2, 28)))
    }
}
