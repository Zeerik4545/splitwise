package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale

// Pure java.text/java.util so it stays JVM unit-testable and minSdk 24 safe (no java.time).

actual fun defaultLocale(): Locale = Locale.getDefault()

actual object Formatters {
    /**
     * In the money's own currency, e.g. USD 1050 → "$10.50" (en-US), "10,50 €" for EUR in de-DE.
     * Sign is preserved: -1050 USD → "-$10.50". Exact: minor units go through BigDecimal, never Double.
     * A letter code never touches the digits: "PKR 411.00" (narrow no-break space), not Android's "PKR411.00".
     */
    actual fun money(money: Money, locale: Locale): String {
        val digits = Currencies.minorDigits(money.currency)
        return NumberFormat.getCurrencyInstance(locale).apply {
            currency = Currency.getInstance(money.currency.code)
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(BigDecimal.valueOf(money.minorUnits, digits)).replace(LetterThenDigit, "\u202F")
    }

    private val LetterThenDigit = Regex("(?<=\\p{L})(?=\\p{Nd})")

    /**
     * A count for a `%N$d` argument of a Compose resource string, e.g. 5 → "5" (en), "٥" (ar-EG).
     * Compose resources insert `arg.toString()` (ASCII digits); Android's `getString(id, n)` used
     * `String.format(locale, …)`, so callers pass this to keep the locale's digits.
     */
    actual fun count(n: Int, locale: Locale): String = String.format(locale, "%d", n)

    actual fun percent(basisPoints: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).format(BigDecimal.valueOf(basisPoints.toLong(), 2).stripTrailingZeros())

    /**
     * The bare amount as a user would type it in [locale], e.g. "1234.50" (en-US) or "1234,50" (de-DE):
     * no symbol, no grouping, so [com.example.splitwise.domain.money.MoneyParser] reads it back exactly.
     */
    actual fun plainAmount(money: Money, locale: Locale): String {
        val digits = Currencies.minorDigits(money.currency)
        return NumberFormat.getNumberInstance(locale).apply {
            isGroupingUsed = false
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(BigDecimal.valueOf(money.minorUnits, digits))
    }

    /** Short date for list rows, e.g. "Oct 20"; adds the year only when it isn't the current year. */
    actual fun shortDate(timestamp: Long, locale: Locale): String {
        val date = Date(timestamp)
        val sameYear = Calendar.getInstance().run {
            val now = get(Calendar.YEAR)
            time = date
            get(Calendar.YEAR) == now
        }
        val format = if (sameYear) {
            SimpleDateFormat(monthDayPattern(locale), locale)
        } else {
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
        }
        return format.format(date)
    }

    /** A dated row's date column, short month over day: ("Oct", "20"). Standalone month forms ("LLL"), not "of October". */
    actual fun monthAndDay(timestamp: Long, locale: Locale): Pair<String, String> =
        Date(timestamp).let { SimpleDateFormat("LLL", locale).format(it) to SimpleDateFormat("d", locale).format(it) }

    /**
     * A month header in a dated list, e.g. "October 2026".
     * ponytail: fixed month-then-year order; use a "yMMMM" skeleton once Formatters can take an Android dependency.
     */
    actual fun monthYear(timestamp: Long, locale: Locale): String =
        SimpleDateFormat("LLLL y", locale).format(Date(timestamp))

    /** Full date + time for details, e.g. "Oct 20, 2026, 6:37 PM". */
    actual fun dateTime(timestamp: Long, locale: Locale): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(timestamp))

    actual fun currencyName(code: String): String = Currency.getInstance(code).displayName

    /**
     * Locale's MEDIUM date pattern with the year field stripped ("MMM d, y" → "MMM d", "d MMM y" → "d MMM").
     * ponytail: pattern surgery instead of ICU skeletons (android.icu / DateFormat.getBestDateTimePattern
     * aren't JVM-testable); swap to a skeleton "MMMd" once Formatters can take an Android dependency.
     */
    private fun monthDayPattern(locale: Locale): String {
        val medium = (DateFormat.getDateInstance(DateFormat.MEDIUM, locale) as? SimpleDateFormat)?.toPattern()
            ?: return "MMM d"
        return medium
            .replace(Regex("[\\s,./-]*y+[\\s,./-]*(?:г\\.|年)?"), " ")
            .replace(Regex("(\\s*'[^']*')+\\s*$"), "") // dangling literal, e.g. pt "d 'de' MMM 'de'"
            .trim(' ', ',', '.', '/', '-')
            .ifEmpty { "MMM d" }
    }
}
