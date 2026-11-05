package com.example.splitwise.ui.format

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/** The part of FormattersTest that needs to change the JVM's default time zone. */
class FormattersJvmTest {
    private val savedZone: TimeZone = TimeZone.getDefault()

    @AfterTest
    fun tearDown() = TimeZone.setDefault(savedZone)

    @Test
    fun dateTime_usesDefaultTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val ts = Calendar.getInstance().apply { clear(); set(2026, Calendar.OCTOBER, 20, 18, 37) }.timeInMillis // 18:37 UTC
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo")) // UTC+9 → 03:37 next day
        val s = Formatters.dateTime(ts, Locale.GERMANY)
        assertTrue(s.contains("03:37"), s)
        assertTrue(s.contains("21"), s)
    }
}
