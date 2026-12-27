package ru.momento.app.ui

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

internal object AgeEligibility {
    const val MIN_AGE = 13
    private val format = DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT)
    private val earliestBirthDate = LocalDate.of(1900, 1, 1)

    enum class Result { INVALID_DATE, UNDERAGE, ELIGIBLE }

    fun evaluate(input: String, today: LocalDate): Result {
        val birthDate = try {
            LocalDate.parse(input, format)
        } catch (_: DateTimeParseException) {
            return Result.INVALID_DATE
        }
        if (birthDate < earliestBirthDate || birthDate > today) return Result.INVALID_DATE
        return if (birthDate.plusYears(MIN_AGE.toLong()) > today) Result.UNDERAGE else Result.ELIGIBLE
    }
}
