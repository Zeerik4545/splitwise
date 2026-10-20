package com.example.splitwise.ui.format

import com.example.splitwise.domain.financial.CurrencyUtils
import java.text.DateFormat
import java.util.Date
import java.util.Locale

// M2 scaffold: final API, placeholder bodies. The formatting agent makes these locale-aware.
// Amounts are USD until M3 introduces Money(minorUnits, currency).

/** The one place UI code turns money and dates into text. */
object Formatters {
    /** e.g. 1050 → "$10.50" (en-US), "10,50 $US" (fr-FR). Sign is preserved: -1050 → "-$10.50". */
    fun moneyCents(cents: Long, locale: Locale = Locale.getDefault()): String = CurrencyUtils.formatCents(cents)

    /** Convenience for the current Double-based models. */
    fun money(amount: Double, locale: Locale = Locale.getDefault()): String = moneyCents(CurrencyUtils.toCents(amount), locale)

    /** Short date for list rows, e.g. "Oct 20". */
    fun shortDate(timestamp: Long, locale: Locale = Locale.getDefault()): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(timestamp))

    /** Full date + time for details, e.g. "Oct 20, 2026, 6:37 PM". */
    fun dateTime(timestamp: Long, locale: Locale = Locale.getDefault()): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(timestamp))
}
