package com.example.splitwise.ui.format

import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.PlatformLocale
import com.example.splitwise.domain.money.numberSymbols

/** The locale UI text is formatted in: `Locale.getDefault()` on Android, `NSLocale.currentLocale` on iOS. */
expect fun defaultLocale(): PlatformLocale

/** [locale]'s decimal mark, e.g. '.' (en-US), ',' (de-DE). */
fun decimalSeparator(locale: PlatformLocale): Char = numberSymbols(locale).decimalSeparator

/**
 * The one place UI code turns money and dates into text. java.text on Android, NSNumberFormatter/NSDateFormatter on
 * iOS. Dates are in the device's time zone.
 */
expect object Formatters {
    /**
     * In the money's own currency, e.g. USD 1050 → "$10.50" (en-US), "10,50 €" for EUR in de-DE.
     * Sign is preserved: -1050 USD → "-$10.50". Exact: minor units never go through a Double.
     * A letter code never touches the digits: "PKR 411.00" (narrow no-break space), not Android's "PKR411.00".
     */
    fun money(money: Money, locale: PlatformLocale = defaultLocale()): String

    /**
     * A count for a `%N$d` argument of a Compose resource string, e.g. 5 → "5" (en), "٥" (ar-EG).
     * Compose resources insert `arg.toString()` (ASCII digits), so callers pass this to keep the locale's digits.
     */
    fun count(n: Int, locale: PlatformLocale = defaultLocale()): String

    /**
     * The bare amount as a user would type it in [locale], e.g. "1234.50" (en-US) or "1234,50" (de-DE):
     * no symbol, no grouping, so [com.example.splitwise.domain.money.MoneyParser] reads it back exactly.
     */
    fun plainAmount(money: Money, locale: PlatformLocale = defaultLocale()): String

    /** [basisPoints] as a percent number without the sign, e.g. 1250 → "12.5", 10000 → "100" (en-US). */
    fun percent(basisPoints: Int, locale: PlatformLocale = defaultLocale()): String

    /** Short date for list rows, e.g. "Oct 20"; adds the year only when it isn't the current year. */
    fun shortDate(timestamp: Long, locale: PlatformLocale = defaultLocale()): String

    /** A dated row's date column, short month over day: ("Oct", "20"). Standalone month forms ("LLL"), not "of October". */
    fun monthAndDay(timestamp: Long, locale: PlatformLocale = defaultLocale()): Pair<String, String>

    /** A month header in a dated list, e.g. "October 2026". */
    fun monthYear(timestamp: Long, locale: PlatformLocale = defaultLocale()): String

    /** Full date + time for details, e.g. "Oct 20, 2026, 6:37 PM". */
    fun dateTime(timestamp: Long, locale: PlatformLocale = defaultLocale()): String

    /** The currency's name in the device language, e.g. "US Dollar" for "USD". */
    fun currencyName(code: String): String
}
