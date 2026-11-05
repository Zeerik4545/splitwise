package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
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

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    @Test
    fun money_usd_enUS() {
        assertEquals("\$10.50", Formatters.money(usd(1050), Locale.US))
        assertEquals("-\$10.50", Formatters.money(usd(-1050), Locale.US))
        assertEquals("\$0.00", Formatters.money(usd(0), Locale.US))
        assertEquals("\$1,234,567.89", Formatters.money(usd(123_456_789), Locale.US))
        assertEquals("\$0.01", Formatters.money(usd(1), Locale.US))
    }

    @Test
    fun money_noFloatingPointDriftOnHugeValues() {
        // 2^53 + 1 cents can't be represented exactly as a Double; BigDecimal keeps the last digit.
        assertEquals("\$90,071,992,547,409.93", Formatters.money(usd(9_007_199_254_740_993L), Locale.US))
    }

    @Test
    fun money_usesTheMoneysOwnCurrency() {
        val eurDe = Formatters.money(Money(123_456_789, Currencies.EUR), Locale.GERMANY).plainSpaces()
        assertTrue(eurDe, eurDe.contains("1.234.567,89"))
        assertTrue(eurDe, eurDe.contains("€"))
        assertEquals("€10.50", Formatters.money(Money(1050, Currencies.EUR), Locale.US))
        val eurFr = Formatters.money(Money(-1050, Currencies.EUR), Locale.FRANCE).plainSpaces()
        assertTrue(eurFr, eurFr.contains("10,50") && eurFr.contains("€"))
        assertTrue(eurFr, eurFr.contains("-") || eurFr.contains("−"))

        val pkrUs = Formatters.money(Money(123_456, Currencies.PKR), Locale.US).plainSpaces()
        assertTrue(pkrUs, pkrUs.contains("1,234.56"))
        assertTrue(pkrUs, pkrUs.contains("PKR") || pkrUs.contains("Rs"))
        assertFalse(pkrUs, Regex("\\p{L}\\p{Nd}").containsMatchIn(pkrUs)) // "PKR 1,234.56", never "PKR1,234.56"
        assertFalse(pkrUs, pkrUs.contains("\$"))
        // Always the currency's 2 minor digits, even in a locale whose own currency has none.
        val pkrPk = Formatters.money(Money(900_000, Currencies.PKR), Locale("en", "PK")).plainSpaces()
        assertTrue(pkrPk, pkrPk.contains("9,000.00"))
    }

    @Test
    fun usesDefaultLocale() {
        assertEquals("\$10.50", Formatters.money(usd(1050)))
    }

    @Test
    fun plainAmount_roundTripsThroughMoneyParser() {
        for (locale in listOf(Locale.US, Locale.GERMANY, Locale.FRANCE, Locale("en", "IN"), Locale("ar", "SA"))) {
            for (money in listOf(usd(1), usd(1050), usd(123_456_789), Money(900_000, Currencies.PKR), Money(5, Currencies.SAR))) {
                val text = Formatters.plainAmount(money, locale)
                assertEquals("$locale '$text'", MoneyParseResult.Ok(money), MoneyParser.parse(text, money.currency, locale))
            }
        }
        assertEquals("1234567.89", Formatters.plainAmount(usd(123_456_789), Locale.US))
        assertEquals("10,50", Formatters.plainAmount(usd(1050), Locale.GERMANY))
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
    fun monthAndDay_andMonthYear() {
        val ts = timestamp(2026, Calendar.OCTOBER, 9)
        assertEquals("Oct" to "9", Formatters.monthAndDay(ts, Locale.US))
        assertEquals("October 2026", Formatters.monthYear(ts, Locale.US))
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

    @Test
    fun count_usesTheLocaleDigits() {
        assertEquals("12", Formatters.count(12, Locale.US))
        assertEquals("\u06F1\u06F2", Formatters.count(12, Locale.forLanguageTag("fa-IR")))
    }
}
