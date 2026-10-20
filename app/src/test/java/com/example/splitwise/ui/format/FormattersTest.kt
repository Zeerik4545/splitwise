package com.example.splitwise.ui.format

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class FormattersTest {
    private lateinit var savedLocale: Locale
    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        savedZone = TimeZone.getDefault()
        Locale.setDefault(Locale.US)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(savedLocale)
        TimeZone.setDefault(savedZone)
    }

    /** JDK locale data uses NBSP / narrow NBSP as group and symbol separators; normalize for asserts. */
    private fun String.plainSpaces() = replace(' ', ' ').replace(' ', ' ')

    private fun timestamp(year: Int, month: Int, day: Int, hour: Int = 18, minute: Int = 37): Long =
        Calendar.getInstance().apply { clear(); set(year, month, day, hour, minute) }.timeInMillis

    private val thisYear get() = Calendar.getInstance().get(Calendar.YEAR)

    @Test
    fun moneyCents_enUS() {
        assertEquals("$10.50", Formatters.moneyCents(1050, Locale.US))
        assertEquals("-$10.50", Formatters.moneyCents(-1050, Locale.US))
        assertEquals("$0.00", Formatters.moneyCents(0, Locale.US))
        assertEquals("$1,234,567.89", Formatters.moneyCents(123_456_789, Locale.US))
        assertEquals("$0.01", Formatters.moneyCents(1, Locale.US))
    }

    @Test
    fun moneyCents_noFloatingPointDriftOnHugeValues() {
        // 2^53 + 1 cents can't be represented exactly as a Double; BigDecimal keeps the last digit.
        assertEquals("$90,071,992,547,409.93", Formatters.moneyCents(9_007_199_254_740_993L, Locale.US))
    }

    @Test
    fun moneyCents_deDE() {
        val s = Formatters.moneyCents(123_456_789, Locale.GERMANY).plainSpaces()
        assertTrue(s, s.contains("1.234.567,89"))
        assertTrue(s, s.contains("$"))
        val neg = Formatters.moneyCents(-1050, Locale.GERMANY).plainSpaces()
        assertTrue(neg, neg.contains("10,50"))
        assertTrue(neg, neg.contains("-") || neg.contains("−"))
    }

    @Test
    fun moneyCents_frFR() {
        val s = Formatters.moneyCents(123_456_789, Locale.FRANCE).plainSpaces()
        assertTrue(s, s.contains("1 234 567,89"))
        assertTrue(s, s.contains("$"))
        val neg = Formatters.moneyCents(-1050, Locale.FRANCE).plainSpaces()
        assertTrue(neg, neg.contains("10,50"))
        assertTrue(neg, neg.contains("-") || neg.contains("−"))
    }

    @Test
    fun money_delegatesViaCents() {
        assertEquals("$0.30", Formatters.money(0.1 + 0.2, Locale.US))
        assertEquals("-$10.50", Formatters.money(-10.5, Locale.US))
    }

    @Test
    fun usesDefaultLocale() {
        assertEquals("$10.50", Formatters.moneyCents(1050))
    }

    @Test
    fun shortDate_sameYearOmitsYear() {
        val s = Formatters.shortDate(timestamp(thisYear, Calendar.OCTOBER, 20), Locale.US)
        assertEquals("Oct 20", s)
    }

    @Test
    fun shortDate_otherYearIncludesYear() {
        assertEquals("Oct 20, 2019", Formatters.shortDate(timestamp(2019, Calendar.OCTOBER, 20), Locale.US))
    }

    @Test
    fun shortDate_isLocaleAware() {
        val ts = timestamp(thisYear, Calendar.OCTOBER, 20)
        for (locale in listOf(Locale.GERMANY, Locale.FRANCE, Locale.JAPAN, Locale("pt", "BR"), Locale("ru", "RU"))) {
            val s = Formatters.shortDate(ts, locale)
            assertTrue("$locale: $s", s.contains("20"))
            assertFalse("$locale: $s", s.contains(thisYear.toString()))
            assertFalse("$locale: '$s' has dangling punctuation", s.trimEnd() != s || s.endsWith(","))
        }
        val other = Formatters.shortDate(timestamp(2019, Calendar.OCTOBER, 20), Locale.GERMANY)
        assertTrue(other, other.contains("2019"))
    }

    @Test
    fun dateTime_containsDateAndTime() {
        val s = Formatters.dateTime(timestamp(2026, Calendar.OCTOBER, 20, 18, 37), Locale.US).plainSpaces()
        assertTrue(s, s.contains("Oct 20, 2026"))
        assertTrue(s, s.contains("6:37"))
        assertTrue(s, s.contains("PM"))
        val de = Formatters.dateTime(timestamp(2026, Calendar.OCTOBER, 20, 18, 37), Locale.GERMANY)
        assertTrue(de, de.contains("18:37"))
        assertTrue(de, de.contains("2026"))
    }

    @Test
    fun dateTime_usesDefaultTimeZone() {
        val ts = timestamp(2026, Calendar.OCTOBER, 20, 18, 37) // 18:37 UTC
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo")) // UTC+9 → 03:37 next day
        val s = Formatters.dateTime(ts, Locale.GERMANY)
        assertTrue(s, s.contains("03:37"))
        assertTrue(s, s.contains("21"))
    }
}
