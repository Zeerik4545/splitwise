package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.cachedFormatter
import com.example.splitwise.domain.money.decimalFormatter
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
import platform.Foundation.NSTimeZone
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.defaultTimeZone

actual fun defaultLocale(): NSLocale = NSLocale.currentLocale

actual object Formatters {
    actual fun money(money: Money, locale: NSLocale): String {
        val digits = Currencies.minorDigits(money.currency)
        return cachedFormatter("money", locale, money.currency.code) {
            NSNumberFormatter().apply {
                this.locale = locale
                numberStyle = NSNumberFormatterCurrencyStyle
                currencyCode = money.currency.code
                minimumFractionDigits = digits.toULong()
                maximumFractionDigits = digits.toULong()
            }
        }.format(decimal(money.minorUnits, digits)).replace(LetterThenDigit, " ")
    }

    private val LetterThenDigit = Regex("(?<=\\p{L})(?=\\p{Nd})")

    actual fun count(n: Int, locale: NSLocale): String = plain(locale, 0).format(NSNumber(int = n))

    actual fun plainAmount(money: Money, locale: NSLocale): String {
        val digits = Currencies.minorDigits(money.currency)
        return plain(locale, digits).format(decimal(money.minorUnits, digits))
    }

    // Decimal style keeps up to 3 fraction digits and groups, like Android's NumberFormat.getNumberInstance.
    actual fun percent(basisPoints: Int, locale: NSLocale): String = decimalFormatter(locale).format(decimal(basisPoints.toLong(), 2))

    // "MMMd" is a skeleton: the locale orders it ("Oct 20", "20. Okt.", "10月20日").
    actual fun shortDate(timestamp: Long, locale: NSLocale): String {
        val date = date(timestamp)
        val calendar = NSCalendar.currentCalendar
        val sameYear = calendar.component(NSCalendarUnitYear, date) == calendar.component(NSCalendarUnitYear, NSDate())
        val formatter = if (sameYear) dates(locale, "MMMd") { setLocalizedDateFormatFromTemplate("MMMd") }
        else dates(locale, "medium") { dateStyle = NSDateFormatterMediumStyle }
        return formatter.stringFromDate(date)
    }

    actual fun monthAndDay(timestamp: Long, locale: NSLocale): Pair<String, String> = date(timestamp).let {
        dates(locale, "LLL") { dateFormat = "LLL" }.stringFromDate(it) to dates(locale, "d") { dateFormat = "d" }.stringFromDate(it)
    }

    actual fun monthYear(timestamp: Long, locale: NSLocale): String =
        dates(locale, "LLLL y") { dateFormat = "LLLL y" }.stringFromDate(date(timestamp))

    actual fun dateTime(timestamp: Long, locale: NSLocale): String = dates(locale, "medium+short") {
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

    /** Decimal style without grouping, exactly [digits] fraction digits. */
    private fun plain(locale: NSLocale, digits: Int) = cachedFormatter("plain", locale, digits) {
        NSNumberFormatter().apply {
            this.locale = locale
            numberStyle = NSNumberFormatterDecimalStyle
            usesGroupingSeparator = false
            minimumFractionDigits = digits.toULong()
            maximumFractionDigits = digits.toULong()
        }
    }

    /** [kind] names what [setup] does. The time zone is in the key, so a changed zone gets a new formatter. */
    private fun dates(locale: NSLocale, kind: String, setup: NSDateFormatter.() -> Unit): NSDateFormatter {
        val zone = NSTimeZone.defaultTimeZone
        return cachedFormatter("date", kind, locale, zone) {
            NSDateFormatter().apply {
                this.locale = locale
                timeZone = zone
                timeStyle = NSDateFormatterNoStyle
                setup()
            }
        }
    }
}
