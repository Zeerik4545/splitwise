package com.example.splitwise.domain.activity

import java.util.Calendar
import java.util.TimeZone

actual typealias PlatformTimeZone = TimeZone

internal actual fun systemTimeZone(): PlatformTimeZone = TimeZone.getDefault()

internal actual fun localMidnight(utcMillis: Long, plusDays: Int, zone: PlatformTimeZone): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance(zone).apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH))
        add(Calendar.DAY_OF_MONTH, plusDays)
    }.timeInMillis
}

internal actual fun localDayStart(t: Long, zone: PlatformTimeZone): Long = Calendar.getInstance(zone).apply {
    timeInMillis = t
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis
