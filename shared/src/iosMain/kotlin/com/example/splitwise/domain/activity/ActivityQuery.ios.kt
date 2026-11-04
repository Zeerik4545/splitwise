package com.example.splitwise.domain.activity

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

actual abstract class PlatformTimeZone {
    internal abstract val zone: TimeZone
}

internal fun TimeZone.asPlatform(): PlatformTimeZone = object : PlatformTimeZone() {
    override val zone = this@asPlatform
}

internal actual fun systemTimeZone(): PlatformTimeZone = TimeZone.currentSystemDefault().asPlatform()

// atStartOfDayIn = the first instant of that date, like the Android Calendar code (after a DST gap at midnight).
internal actual fun localMidnight(utcMillis: Long, plusDays: Int, zone: PlatformTimeZone): Long =
    Instant.fromEpochMilliseconds(utcMillis).toLocalDateTime(TimeZone.UTC).date
        .plus(plusDays, DateTimeUnit.DAY)
        .atStartOfDayIn(zone.zone).toEpochMilliseconds()

internal actual fun localDayStart(t: Long, zone: PlatformTimeZone): Long =
    Instant.fromEpochMilliseconds(t).toLocalDateTime(zone.zone).date.atStartOfDayIn(zone.zone).toEpochMilliseconds()
