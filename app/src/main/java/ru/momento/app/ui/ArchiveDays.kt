package ru.momento.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import ru.momento.app.data.LocalMoment

internal fun archiveDays(
    moments: List<LocalMoment>,
    zone: ZoneId
): Map<LocalDate, List<LocalMoment>> =
    moments.sortedWith(compareBy<LocalMoment> { it.capturedAtMillis }.thenBy { it.id })
        .groupBy { Instant.ofEpochMilli(it.capturedAtMillis).atZone(zone).toLocalDate() }
        .toSortedMap(reverseOrder())
