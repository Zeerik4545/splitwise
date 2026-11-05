package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSDecimalNumber
import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCurrencyCode
import platform.Foundation.NSNumber
import platform.Foundation.NSNumberFormatter
import platform.Foundation.NSNumberFormatterCurrencyStyle
import platform.Foundation.NSNumberFormatterDecimalStyle
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970

actual fun defaultLocale(): NSLocale = NSLocale.currentLocale

actual object Formatters {
    actual fun money(money: Money, locale: NSLocale): String {
        val digits = Currencies.minorDigits(money.currency)
        return NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterCurrencyStyle
            currencyCode = money.currency.code
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }.format(decimal(money.minorUnits, digits)).replace(LetterThenDigit, " ")
    }

    private val LetterThenDigit = Regex("(?<=\\p{L})(?=\\p{Nd})")

    actual fun count(n: Int, locale: NSLocale): String = NSNumberFormatter().apply {
        this.locale = locale
        numberStyle = NSNumberFormatterDecimalStyle
        usesGroupingSeparator = false
    }.format(NSNumber(int = n))

    actual fun plainAmount(money: Money, locale: NSLocale): String {
        val digits = Currencies.minorDigits(money.currency)
        return NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = false
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }.format(decimal(money.minorUnits, digits))
    }

    // Decimal style keeps up to 3 fraction digits and groups, like Android's NumberFormat.getNumberInstance.
    actual fun percent(basisPoints: Int, locale: NSLocale): String = NSNumberFormatter().apply {
        this.locale = locale
        numberStyle = NSNumberFormatterDecimalStyle
    }.format(decimal(basisPoints.toLong(), 2))

    // "MMMd" is a skeleton: the locale orders it ("Oct 20", "20. Okt.", "10月20日").
    actual fun shortDate(timestamp: Long, locale: NSLocale): String {
        val date = date(timestamp)
        val calendar = NSCalendar.currentCalendar
        val sameYear = calendar.component(NSCalendarUnitYear, date) == calendar.component(NSCalendarUnitYear, NSDate())
        return dates(locale) {
            if (sameYear) setLocalizedDateFormatFromTemplate("MMMd") else dateStyle = NSDateFormatterMediumStyle
        }.stringFromDate(date)
    }

    actual fun monthAndDay(timestamp: Long, locale: NSLocale): Pair<String, String> =
        date(timestamp).let { dates(locale) { dateFormat = "LLL" }.stringFromDate(it) to dates(locale) { dateFormat = "d" }.stringFromDate(it) }

    actual fun monthYear(timestamp: Long, locale: NSLocale): String = dates(locale) { dateFormat = "LLLL y" }.stringFromDate(date(timestamp))

    actual fun dateTime(timestamp: Long, locale: NSLocale): String = dates(locale) {
        dateStyle = NSDateFormatterMediumStyle
        timeStyle = NSDateFormatterShortStyle
    }.stringFromDate(date(timestamp))

    actual fun currencyName(code: String): String = NSLocale.currentLocale.displayNameForKey(NSLocaleCurrencyCode, code) ?: code

    /** [minor] / 10^[digits], exact (no Double). */
    private fun decimal(minor: Long, digits: Int): NSDecimalNumber =
        // Long.MIN_VALUE: -minor overflows back to itself, and its toULong() is still the right magnitude (2^63).
        NSDecimalNumber(mantissa = (if (minor < 0) -minor else minor).toULong(), exponent = (-digits).toShort(), isNegative = minor < 0)

    private fun NSNumberFormatter.format(n: NSNumber): String = stringFromNumber(n).orEmpty()

    private fun date(timestamp: Long) = NSDate.dateWithTimeIntervalSince1970(timestamp / 1000.0)

    private fun dates(locale: NSLocale, setup: NSDateFormatter.() -> Unit) = NSDateFormatter().apply {
        this.locale = locale
        timeStyle = NSDateFormatterNoStyle
        setup()
    }
}
