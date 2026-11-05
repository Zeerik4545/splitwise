package com.example.splitwise.ui.expense.composer

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

private fun Long.local(zone: TimeZone = TimeZone.currentSystemDefault()) = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone)

actual fun localDateAsUtc(millis: Long): Long = millis.local().date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

// Like Calendar.set on a lenient calendar: a time that falls in a DST gap moves forward.
actual fun utcDateAsLocal(utcMillis: Long, keepTimeOf: Long): Long {
    val zone = TimeZone.currentSystemDefault()
    return LocalDateTime(utcMillis.local(TimeZone.UTC).date, keepTimeOf.local(zone).time).toInstant(zone).toEpochMilliseconds()
}

actual fun sameDay(a: Long, b: Long): Boolean = a.local().date == b.local().date

actual fun thisTimeYesterday(): Long =
    Clock.System.now().minus(1, DateTimeUnit.DAY, TimeZone.currentSystemDefault()).toEpochMilliseconds()
