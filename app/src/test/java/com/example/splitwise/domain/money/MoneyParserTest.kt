package com.example.splitwise.domain.money

import com.example.splitwise.domain.money.MoneyParseResult.Invalid.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

class MoneyParserTest {

    private val enUS = Locale.US
    private val deDE = Locale.GERMANY
    private val frFR = Locale.FRANCE
    private val enIN = Locale("en", "IN")
    private val arAE = Locale("ar", "AE")

    private fun parse(input: String, locale: Locale, currency: CurrencyCode = Currencies.USD) =
        MoneyParser.parse(input, currency, locale)

    private fun assertOk(expectedMinor: Long, input: String, locale: Locale, currency: CurrencyCode = Currencies.USD) =
        assertEquals("'$input' in $locale", MoneyParseResult.Ok(Money(expectedMinor, currency)), parse(input, locale, currency))

    private fun assertInvalid(reason: Reason, input: String, locale: Locale, currency: CurrencyCode = Currencies.USD) =
        assertEquals("'$input' in $locale", MoneyParseResult.Invalid(reason), parse(input, locale, currency))

    @Test
    fun enUS_accepts() {
        listOf(
            "1,234.56" to 123456L, "10" to 1000L, "10.5" to 1050L, "10.50" to 1050L, "0.01" to 1L,
            ".5" to 50L, "10." to 1000L, "007" to 700L, "1,234,567" to 123456700L,
            "  12.34  " to 1234L, "$12.34" to 1234L, "$ 12.34" to 1234L, "USD 12.34" to 1234L,
            "usd12" to 1200L, "12.34 USD" to 1234L, "US$5" to 500L,
            "1 234.56" to 123456L, // spaces always count as grouping
            "1,00,000.50" to 10000050L, // lakh grouping accepted everywhere
            "1,000,000,000" to Money.MAX_MINOR_UNITS,
        ).forEach { (input, minor) -> assertOk(minor, input, enUS) }
    }

    @Test
    fun deDE_accepts() {
        assertOk(123456, "1.234,56", deDE, Currencies.EUR)
        assertOk(1050, "10,5", deDE, Currencies.EUR)
        assertOk(1050, "10,50 €", deDE, Currencies.EUR)
        assertOk(1050, "€10,50", deDE, Currencies.EUR)
        assertOk(123456700, "1.234.567", deDE, Currencies.EUR)
        assertOk(123400, "1.234", deDE, Currencies.EUR)
    }

    @Test
    fun frFR_acceptsAllSpaceKinds() {
        listOf("1 234,56", "1 234,56", "1 234,56", "1 234,56", "1 234,56 €").forEach {
            assertOk(123456, it, frFR, Currencies.EUR)
        }
        assertOk(123456, "1234,56", frFR, Currencies.EUR)
    }

    @Test
    fun enIN_lakhGrouping() {
        assertOk(10000050, "1,00,000.50", enIN, Currencies.INR)
        assertOk(1234567800, "1,23,45,678", enIN, Currencies.INR)
        assertOk(10000050, "₹1,00,000.50", enIN, Currencies.INR)
        assertOk(1000, "Rs. 10", enIN, Currencies.INR)
        assertOk(10000000, "100,000", enIN, Currencies.INR) // Western grouping also accepted
        assertInvalid(Reason.AMBIGUOUS_SEPARATOR, "1,00,00", enIN, Currencies.INR)
        assertInvalid(Reason.AMBIGUOUS_SEPARATOR, "100,00,000,00", enIN, Currencies.INR)
    }

    @Test
    fun arabicIndicDigits_acceptedWithLocaleSeparators() {
        // Policy: any single Unicode digit script is accepted; separators follow the locale.
        val dec = DecimalFormatSymbols.getInstance(arAE).decimalSeparator
        assertOk(12345, "١٢٣${dec}٤٥", arAE, Currencies.AED)
        assertOk(12345, "۱۲۳${dec}۴۵", arAE, Currencies.AED) // Extended Arabic-Indic (Persian/Urdu)
        assertOk(1050, "د.إ ١٠${dec}٥", arAE, Currencies.AED)
        assertOk(12345, "١٢٣.٤٥", enUS, Currencies.AED)
        assertInvalid(Reason.NOT_A_NUMBER, "1٢3", enUS) // mixed scripts
    }

    @Test
    fun invalidReasons() {
        val cases = listOf(
            Triple("", enUS, Reason.EMPTY),
            Triple("   ", enUS, Reason.EMPTY),
            Triple("$", enUS, Reason.EMPTY),
            Triple("abc", enUS, Reason.NOT_A_NUMBER),
            Triple("12a", enUS, Reason.NOT_A_NUMBER),
            Triple("1e5", enUS, Reason.NOT_A_NUMBER),
            Triple("+5", enUS, Reason.NOT_A_NUMBER),
            Triple(".", enUS, Reason.NOT_A_NUMBER),
            Triple("-", enUS, Reason.NOT_A_NUMBER),
            Triple("€10", enUS, Reason.NOT_A_NUMBER), // symbol of another currency
            Triple("10.555", enUS, Reason.TOO_MANY_DECIMALS),
            Triple("10.500", enUS, Reason.TOO_MANY_DECIMALS),
            Triple("1,234", deDE, Reason.TOO_MANY_DECIMALS),
            Triple("0", enUS, Reason.NOT_POSITIVE),
            Triple("0.00", enUS, Reason.NOT_POSITIVE),
            Triple("-5", enUS, Reason.NOT_POSITIVE),
            Triple("−5", enUS, Reason.NOT_POSITIVE),
            Triple("-$5", enUS, Reason.NOT_POSITIVE),
            Triple("$-5", enUS, Reason.NOT_POSITIVE),
            Triple("1,000,000,000.01", enUS, Reason.TOO_LARGE),
            Triple("99999999999999999999999", enUS, Reason.TOO_LARGE),
            Triple("1.234,56", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("10,50", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1,2345", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple(",123", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1,,234", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1.2.3", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1.234,5", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1,234 567", enUS, Reason.AMBIGUOUS_SEPARATOR), // mixed grouping characters
            Triple("1'234", enUS, Reason.AMBIGUOUS_SEPARATOR),
            Triple("10.5", deDE, Reason.AMBIGUOUS_SEPARATOR),
            Triple("1,234.56", deDE, Reason.AMBIGUOUS_SEPARATOR),
            Triple("10.5", frFR, Reason.AMBIGUOUS_SEPARATOR), // '.' is neither separator in fr-FR
            Triple("1 23,5", frFR, Reason.AMBIGUOUS_SEPARATOR),
        )
        cases.forEach { (input, locale, reason) -> assertInvalid(reason, input, locale) }
    }

    @Test
    fun maxBoundary() {
        assertOk(Money.MAX_MINOR_UNITS, "1000000000.00", enUS)
        assertInvalid(Reason.TOO_LARGE, "1000000000.01", enUS)
        assertOk(Money.MAX_MINOR_UNITS, "0000001000000000", enUS)
    }

    @Test
    fun ignoresBidiMarks() {
        assertOk(1050, "‏10.50‎", enUS)
    }

    @Test
    fun isTypable_numbersOnly_oneDecimalMark_capsDecimals() {
        listOf("", "1", "12.5", "1,234.50", "0.").forEach { assertTrue(it, MoneyParser.isTypable(it, 2, enUS)) }
        listOf("12a", "$10", "1.2.3", "1.234", "-5", "1 0").forEach { assertFalse(it, MoneyParser.isTypable(it, 2, enUS)) }
        assertTrue(MoneyParser.isTypable("10,50", 2, deDE)) // the locale's decimal mark
        assertTrue(MoneyParser.isTypable("3", 0, enUS))
        assertFalse(MoneyParser.isTypable("3.", 0, enUS)) // shares: whole numbers
    }
}
