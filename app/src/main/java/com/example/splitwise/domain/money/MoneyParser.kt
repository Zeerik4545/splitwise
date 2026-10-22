package com.example.splitwise.domain.money

import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale

/** Outcome of [MoneyParser.parse]. */
sealed interface MoneyParseResult {
    data class Ok(val money: Money) : MoneyParseResult

    data class Invalid(val reason: Reason) : MoneyParseResult {
        enum class Reason {
            /** Blank input (or only a currency symbol). */
            EMPTY,
            /** Letters, unknown symbols, mixed digit scripts, or no digits at all. */
            NOT_A_NUMBER,
            /** More fraction digits than the currency allows. */
            TOO_MANY_DECIMALS,
            /** Zero or negative. */
            NOT_POSITIVE,
            /** Above [Money.MAX_MINOR_UNITS]. */
            TOO_LARGE,
            /** A separator that may mean decimal or grouping; see [MoneyParser]. */
            AMBIGUOUS_SEPARATOR,
        }
    }
}

/**
 * Parses a user-typed positive amount into [Money], strictly and without floating point.
 *
 * Accepted:
 * - Digits of any single Unicode decimal script (ASCII, Arabic-Indic, Devanagari, …), not mixed.
 * - At most one decimal separator: the locale's `DecimalFormatSymbols.decimalSeparator`.
 * - Grouping separators in the integer part only: the locale's grouping separator, or any
 *   space (space, NBSP, narrow NBSP, thin space). One grouping character per input. Groups
 *   must sit in valid positions, either Western (`1,234,567`) or Indian lakh (`12,34,567`),
 *   in every locale.
 * - A leading or trailing currency code or symbol of [currency] only (e.g. `$`, `US$`,
 *   `USD`, `€`, `₹`, `Rs`); a leading `-` / `−` is recognised only to report `NOT_POSITIVE`.
 * - Invisible formatting characters (bidi marks) and surrounding whitespace are ignored.
 *
 * Ambiguity rule (`AMBIGUOUS_SEPARATOR`): a grouping separator must be followed by exactly a
 * full group (3 digits, or 2 in lakh positions). Since every supported currency has 2 minor
 * digits, a correctly placed group can never be read as a valid decimal, so it is accepted;
 * anything else (`10,50` in en-US, `10.5` in de-DE, a separator after the decimal mark, two
 * decimal marks, or a `.`/`,`/`'` that is neither of the locale's separators) is rejected
 * rather than guessed.
 */
object MoneyParser {

    /**
     * Whether [input] may stand in a number field as it's typed: digits, the locale's grouping separator, and at
     * most one decimal separator with at most [maxDecimals] digits after it (0: whole numbers only). Letters,
     * symbols and a pasted "$10" are refused at the field; [parse] still has the final word on save.
     */
    fun isTypable(input: String, maxDecimals: Int, locale: Locale): Boolean {
        val symbols = DecimalFormatSymbols.getInstance(locale)
        if (!input.all { Character.isDigit(it) || it == symbols.decimalSeparator || it == symbols.groupingSeparator }) return false
        val parts = input.split(symbols.decimalSeparator)
        return parts.size == 1 || (parts.size == 2 && maxDecimals > 0 && parts[1].length <= maxDecimals)
    }

    fun parse(input: String, currency: CurrencyCode, locale: Locale): MoneyParseResult {
        val symbols = DecimalFormatSymbols.getInstance(locale)
        val minorDigits = Currencies.minorDigits(currency)
        val affixes = currencyAffixes(currency, locale)

        var s = input.filterNot { Character.getType(it) == Character.FORMAT.toInt() }.trimSpace()
        if (s.isEmpty()) return invalid(Reason.EMPTY)
        s = s.stripAffix(affixes)
        val negative = s.firstOrNull()?.let { it == '-' || it == '−' || it == symbols.minusSign } == true
        if (negative) s = s.drop(1).trimSpace().stripAffix(affixes)
        if (s.isEmpty()) return invalid(if (negative) Reason.NOT_A_NUMBER else Reason.EMPTY)

        val decimal = symbols.decimalSeparator
        val grouping = symbols.groupingSeparator
        var zero: Char? = null
        for (c in s) {
            val d = Character.digit(c, 10)
            when {
                d >= 0 -> {
                    if (zero == null) zero = c - d
                    else if (zero != c - d) return invalid(Reason.NOT_A_NUMBER)
                }
                c == decimal || c == grouping || c.isSpaceSeparator() || c in FOREIGN_SEPARATORS -> Unit
                else -> return invalid(Reason.NOT_A_NUMBER)
            }
        }
        if (zero == null) return invalid(Reason.NOT_A_NUMBER)

        val parts = s.split(decimal)
        if (parts.size > 2) return invalid(Reason.AMBIGUOUS_SEPARATOR)
        val intPart = parts[0]
        val fraction = parts.getOrElse(1) { "" }
        if (fraction.any { !it.isDigit() }) return invalid(Reason.AMBIGUOUS_SEPARATOR)
        val intDigits = groupedDigits(intPart, grouping) ?: return invalid(Reason.AMBIGUOUS_SEPARATOR)

        if (negative) return invalid(Reason.NOT_POSITIVE)
        if (fraction.length > minorDigits) return invalid(Reason.TOO_MANY_DECIMALS)

        val digits = (intDigits + fraction.padEnd(minorDigits, '0'))
            .map { Character.digit(it, 10) }
            .dropWhile { it == 0 }
        // MAX_MINOR_UNITS has 12 digits; more than that can't fit, and this also bounds the Long math.
        if (digits.size > 12) return invalid(Reason.TOO_LARGE)
        val minor = digits.fold(0L) { acc, d -> acc * 10 + d }
        return when {
            minor == 0L -> invalid(Reason.NOT_POSITIVE)
            minor > Money.MAX_MINOR_UNITS -> invalid(Reason.TOO_LARGE)
            else -> MoneyParseResult.Ok(Money(minor, currency))
        }
    }

    /** Returns the integer digits with valid grouping removed, or null if grouping is invalid. */
    private fun groupedDigits(intPart: String, grouping: Char): String? {
        val separators = intPart.filter { !it.isDigit() }
        if (separators.isEmpty()) return intPart
        val first = separators[0]
        val sameKind = separators.all { it == first || (it.isSpaceSeparator() && first.isSpaceSeparator()) }
        if (!sameKind || !(first == grouping || first.isSpaceSeparator())) return null

        val groups = intPart.splitOn { it == first || (first.isSpaceSeparator() && it.isSpaceSeparator()) }
        val lead = groups.first().length
        val rest = groups.drop(1).map { it.length }
        val western = lead in 1..3 && rest.all { it == 3 }
        val lakh = lead in 1..2 && rest.last() == 3 && rest.dropLast(1).all { it == 2 }
        return if (western || lakh) groups.joinToString("") else null
    }

    /** Currency code and symbols to strip, longest first so `US$` wins over `$`. */
    private fun currencyAffixes(currency: CurrencyCode, locale: Locale): List<String> =
        (listOf(currency.code, Currency.getInstance(currency.code).getSymbol(locale)) +
            NATIVE_SYMBOLS[currency].orEmpty())
            .distinct()
            .sortedByDescending { it.length }

    private fun String.stripAffix(affixes: List<String>): String {
        for (a in affixes) {
            if (startsWith(a, ignoreCase = true)) return drop(a.length).trimSpace()
            if (endsWith(a, ignoreCase = true)) return dropLast(a.length).trimSpace()
        }
        return this
    }

    private fun String.trimSpace(): String = trim { it.isWhitespace() || it.isSpaceSeparator() }

    private fun Char.isSpaceSeparator(): Boolean = Character.getType(this) == Character.SPACE_SEPARATOR.toInt()

    private fun String.splitOn(predicate: (Char) -> Boolean): List<String> {
        val out = mutableListOf(StringBuilder())
        for (c in this) if (predicate(c)) out += StringBuilder() else out.last().append(c)
        return out.map { it.toString() }
    }

    private fun invalid(reason: Reason) = MoneyParseResult.Invalid(reason)

    // Recognised as separators (so the user gets AMBIGUOUS_SEPARATOR, not NOT_A_NUMBER) when
    // they aren't the locale's own: dot, comma, apostrophes, Arabic decimal/thousands marks.
    private val FOREIGN_SEPARATORS = setOf('.', ',', '\'', '’', '٫', '٬')

    private val NATIVE_SYMBOLS = mapOf(
        Currencies.USD to listOf("$", "US$"),
        Currencies.EUR to listOf("€"),
        Currencies.GBP to listOf("£"),
        Currencies.PKR to listOf("Rs.", "Rs", "₨"),
        Currencies.INR to listOf("₹", "Rs.", "Rs"),
        Currencies.AED to listOf("د.إ"),
        Currencies.SAR to listOf("ر.س", "﷼", "SR"),
    )
}

private typealias Reason = MoneyParseResult.Invalid.Reason
