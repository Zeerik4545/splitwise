package com.example.splitwise.domain.money

import kotlin.jvm.JvmInline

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
        set

    /** The supported currency of an ISO 3166 country code (any case, e.g. "pk"), or null. */
    fun forCountry(country: String?): CurrencyCode? = runCatching {
        regionCurrencyCode(country)?.let(::fromCode)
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
        Money(addExact(minorUnits, sameCurrency(other).minorUnits), currency)

    operator fun minus(other: Money): Money =
        Money(subtractExact(minorUnits, sameCurrency(other).minorUnits), currency)

    operator fun unaryMinus(): Money = Money(negateExact(minorUnits), currency)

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

// Math.addExact / subtractExact / negateExact, which common code lacks: same checks, same exception.
private fun addExact(a: Long, b: Long): Long {
    val r = a + b
    if (((a xor r) and (b xor r)) < 0) throw ArithmeticException("long overflow")
    return r
}

private fun subtractExact(a: Long, b: Long): Long {
    val r = a - b
    if (((a xor b) and (a xor r)) < 0) throw ArithmeticException("long overflow")
    return r
}

private fun negateExact(a: Long): Long {
    if (a == Long.MIN_VALUE) throw ArithmeticException("long overflow")
    return -a
}
