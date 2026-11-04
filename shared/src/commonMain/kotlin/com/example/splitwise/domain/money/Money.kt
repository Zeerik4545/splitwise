package com.example.splitwise.domain.money

import java.util.Currency
import java.util.Locale

/**
 * An ISO 4217 currency code: exactly three uppercase ASCII letters.
 *
 * Only the format is validated here; use [Currencies.isSupported] / [Currencies.fromCode]
 * to check that the app supports it.
 */
@JvmInline
value class CurrencyCode(val code: String) {
    init {
        require(code.length == 3 && code.all { it in 'A'..'Z' }) { "Invalid ISO 4217 code: '$code'" }
    }

    override fun toString(): String = code
}

/** The currencies the app supports (see docs/FIRESTORE_SCHEMA.md). */
object Currencies {
    val USD = CurrencyCode("USD")
    val EUR = CurrencyCode("EUR")
    val GBP = CurrencyCode("GBP")
    val PKR = CurrencyCode("PKR")
    val INR = CurrencyCode("INR")
    val AED = CurrencyCode("AED")
    val SAR = CurrencyCode("SAR")

    /** Supported currencies in display order. */
    val supported: List<CurrencyCode> = listOf(USD, EUR, GBP, PKR, INR, AED, SAR)

    /** A user's currency until they pick one: their country's, set at app start (SplitwiseApp); PKR otherwise. */
    var default: CurrencyCode = PKR
        internal set

    /** The supported currency of an ISO 3166 country code (any case, e.g. "pk"), or null. */
    fun forCountry(country: String?): CurrencyCode? = runCatching {
        fromCode(Currency.getInstance(Locale.Builder().setRegion(country).build()).currencyCode)
    }.getOrNull()

    fun isSupported(code: String): Boolean = supported.any { it.code == code }

    /** The supported currency for [code], or null (e.g. when mapping untrusted Firestore data). */
    fun fromCode(code: String): CurrencyCode? = supported.firstOrNull { it.code == code }

    /** Number of fraction digits in one major unit. 2 for every supported currency. */
    fun minorDigits(currency: CurrencyCode): Int {
        require(currency in supported) { "Unsupported currency: $currency" }
        return 2
    }
}

/**
 * An exact amount of money in integer minor units (e.g. cents) of one [currency].
 *
 * Arithmetic is only defined between amounts of the same currency and throws
 * [IllegalArgumentException] on a mismatch; mixed currencies are never combined.
 * Overflow throws [ArithmeticException] instead of wrapping.
 *
 * The constructor does not enforce [MAX_MINOR_UNITS] (balances may legitimately
 * aggregate past it); user-entered and stored amounts are validated by [MoneyParser]
 * and the split engine.
 */
data class Money(val minorUnits: Long, val currency: CurrencyCode) : Comparable<Money> {

    val isZero: Boolean get() = minorUnits == 0L
    val isPositive: Boolean get() = minorUnits > 0L
    val isNegative: Boolean get() = minorUnits < 0L

    operator fun plus(other: Money): Money =
        Money(Math.addExact(minorUnits, sameCurrency(other).minorUnits), currency)

    operator fun minus(other: Money): Money =
        Money(Math.subtractExact(minorUnits, sameCurrency(other).minorUnits), currency)

    operator fun unaryMinus(): Money = Money(Math.negateExact(minorUnits), currency)

    /** Compares amounts of the same currency; throws [IllegalArgumentException] otherwise. */
    override fun compareTo(other: Money): Int = minorUnits.compareTo(sameCurrency(other).minorUnits)

    private fun sameCurrency(other: Money): Money {
        require(other.currency == currency) { "Currency mismatch: $currency vs ${other.currency}" }
        return other
    }

    companion object {
        /** Largest amount, in minor units, allowed for a single stored field. */
        const val MAX_MINOR_UNITS: Long = 100_000_000_000L

        fun zero(currency: CurrencyCode): Money = Money(0L, currency)
    }
}
