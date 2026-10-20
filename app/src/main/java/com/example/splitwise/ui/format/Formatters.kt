package com.example.splitwise.ui.format

import com.example.splitwise.domain.financial.CurrencyUtils
import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale

// Amounts are USD until M3 introduces Money(minorUnits, currency).
// Pure java.text/java.util so it stays JVM unit-testable and minSdk 24 safe (no java.time).

/** The one place UI code turns money and dates into text. */
object Formatters {
    private val USD: Currency = Currency.getInstance("USD")

    /** e.g. 1050 → "$10.50" (en-US), "10,50 $US" (fr-FR). Sign is preserved: -1050 → "-$10.50". */
    fun moneyCents(cents: Long, locale: Locale = Locale.getDefault()): String =
        NumberFormat.getCurrencyInstance(locale).apply {
            currency = USD
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(BigDecimal.valueOf(cents, 2))

    /** Convenience for the current Double-based models. */
    fun money(amount: Double, locale: Locale = Locale.getDefault()): String = moneyCents(CurrencyUtils.toCents(amount), locale)

    /** Short date for list rows, e.g. "Oct 20"; adds the year only when it isn't the current year. */
    fun shortDate(timestamp: Long, locale: Locale = Locale.getDefault()): String {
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

    /** Full date + time for details, e.g. "Oct 20, 2026, 6:37 PM". */
    fun dateTime(timestamp: Long, locale: Locale = Locale.getDefault()): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(timestamp))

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
