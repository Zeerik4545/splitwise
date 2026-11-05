package com.example.splitwise.ui.expense.composer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

class PickerDatesTest {
    @Test
    fun aPickedDateKeepsTheTimeOfDay_andTodayAndYesterdayAreDifferentDays() {
        val now = Clock.System.now().toEpochMilliseconds()
        val utcMidnight = localDateAsUtc(now)
        assertEquals(0L, utcMidnight % 86_400_000L)
        assertEquals(now, utcDateAsLocal(utcMidnight, keepTimeOf = now))
        assertTrue(sameDay(now, now))
        assertFalse(sameDay(thisTimeYesterday(), now))
        assertEquals(localDateAsUtc(now) - 86_400_000L, localDateAsUtc(thisTimeYesterday()))
    }
}
