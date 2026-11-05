package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.testLocale
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * Runs on the JVM (java.text) and on the iOS simulator (NSNumberFormatter/NSDateFormatter), in the device's time zone.
 * Where the platforms' locale data legitimately differ (spacing, "at" between date and time, iOS's "MMMd" skeleton
 * vs Android's pattern surgery) the checks are on the parts both must have. dateTime_usesDefaultTimeZone needs
 * TimeZone.setDefault, so it is in androidHostTest (FormattersJvmTest).
 */
class FormattersTest {
    private val US = testLocale("en-US")
    private val GERMANY = testLocale("de-DE")
    private val FRANCE = testLocale("fr-FR")

    /** Locale data uses NBSP / narrow NBSP as group and symbol separators; normalize for asserts. */
    private fun String.plainSpaces() = replace('\u00A0', ' ').replace('\u202F', ' ')

    /** [month] is 1-based. */
    private fun timestamp(year: Int, month: Int, day: Int, hour: Int = 18, minute: Int = 37): Long =
        LocalDateTime(year, month, day, hour, minute).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private val thisYear get() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).year

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    @Test
    fun money_usd_enUS() {
        assertEquals("\$10.50", Formatters.money(usd(1050), US))
        assertEquals("-\$10.50", Formatters.money(usd(-1050), US))
        assertEquals("\$0.00", Formatters.money(usd(0), US))
        assertEquals("\$1,234,567.89", Formatters.money(usd(123_456_789), US))
        assertEquals("\$0.01", Formatters.money(usd(1), US))
    }

    @Test
    fun money_noFloatingPointDriftOnHugeValues() {
        // 2^53 + 1 cents can't be represented exactly as a Double; BigDecimal keeps the last digit.
        assertEquals("\$90,071,992,547,409.93", Formatters.money(usd(9_007_199_254_740_993L), US))
    }

    @Test
    fun money_usesTheMoneysOwnCurrency() {
        val eurDe = Formatters.money(Money(123_456_789, Currencies.EUR), GERMANY).plainSpaces()
        assertTrue(eurDe.contains("1.234.567,89"), eurDe)
        assertTrue(eurDe.contains("€"), eurDe)
        assertEquals("€10.50", Formatters.money(Money(1050, Currencies.EUR), US))
        val eurFr = Formatters.money(Money(-1050, Currencies.EUR), FRANCE).plainSpaces()
        assertTrue(eurFr.contains("10,50") && eurFr.contains("€"), eurFr)
        assertTrue(eurFr.contains("-") || eurFr.contains("−"), eurFr)

        val pkrUs = Formatters.money(Money(123_456, Currencies.PKR), US).plainSpaces()
        assertTrue(pkrUs.contains("1,234.56"), pkrUs)
        assertTrue(pkrUs.contains("PKR") || pkrUs.contains("Rs"), pkrUs)
        assertFalse(Regex("\\p{L}\\p{Nd}").containsMatchIn(pkrUs), pkrUs) // "PKR 1,234.56", never "PKR1,234.56"
        assertFalse(pkrUs.contains("\$"), pkrUs)
        // Always the currency's 2 minor digits, even in a locale whose own currency has none.
        val pkrPk = Formatters.money(Money(900_000, Currencies.PKR), testLocale("en-PK")).plainSpaces()
        assertTrue(pkrPk.contains("9,000.00"), pkrPk)
    }

    @Test
    fun usesDefaultLocale() {
        assertEquals(Formatters.money(usd(1050), defaultLocale()), Formatters.money(usd(1050)))
    }

    @Test
    fun plainAmount_roundTripsThroughMoneyParser() {
        for (locale in listOf(US, GERMANY, FRANCE, testLocale("en-IN"), testLocale("ar-SA"))) {
            for (money in listOf(usd(1), usd(1050), usd(123_456_789), Money(900_000, Currencies.PKR), Money(5, Currencies.SAR))) {
                val text = Formatters.plainAmount(money, locale)
                assertEquals(MoneyParseResult.Ok(money), MoneyParser.parse(text, money.currency, locale), "$locale '$text'")
            }
        }
        assertEquals("1234567.89", Formatters.plainAmount(usd(123_456_789), US))
        assertEquals("10,50", Formatters.plainAmount(usd(1050), GERMANY))
    }

    @Test
    fun shortDate_sameYearOmitsYear() {
        val s = Formatters.shortDate(timestamp(thisYear, 10, 20), US)
        assertEquals("Oct 20", s)
    }

    @Test
    fun shortDate_otherYearIncludesYear() {
        assertEquals("Oct 20, 2019", Formatters.shortDate(timestamp(2019, 10, 20), US))
    }

    @Test
    fun shortDate_isLocaleAware() {
        val ts = timestamp(thisYear, 10, 20)
        for (locale in listOf(GERMANY, FRANCE, testLocale("ja-JP"), testLocale("pt-BR"), testLocale("ru-RU"))) {
            val s = Formatters.shortDate(ts, locale)
            assertTrue(s.contains("20"), "$locale: $s")
            assertFalse(s.contains(thisYear.toString()), "$locale: $s")
            assertFalse(s.trimEnd() != s || s.endsWith(","), "$locale: '$s' has dangling punctuation")
        }
        val other = Formatters.shortDate(timestamp(2019, 10, 20), GERMANY)
        assertTrue(other.contains("2019"), other)
    }

    @Test
    fun monthAndDay_andMonthYear() {
        val ts = timestamp(2026, 10, 9)
        assertEquals("Oct" to "9", Formatters.monthAndDay(ts, US))
        assertEquals("October 2026", Formatters.monthYear(ts, US))
    }

    @Test
    fun dateTime_containsDateAndTime() {
        val s = Formatters.dateTime(timestamp(2026, 10, 20, 18, 37), US).plainSpaces()
        assertTrue(s.contains("Oct 20, 2026"), s)
        assertTrue(s.contains("6:37"), s)
        assertTrue(s.contains("PM"), s)
        val de = Formatters.dateTime(timestamp(2026, 10, 20, 18, 37), GERMANY)
        assertTrue(de.contains("18:37"), de)
        assertTrue(de.contains("2026"), de)
    }

    @Test
    fun count_usesTheLocaleDigits() {
        assertEquals("12", Formatters.count(12, US))
        assertEquals("\u06F1\u06F2", Formatters.count(12, testLocale("fa-IR")))
    }
}
