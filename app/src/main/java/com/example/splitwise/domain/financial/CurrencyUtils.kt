package com.example.splitwise.domain.financial

import com.example.splitwise.data.model.Split
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Minor-unit (integer cents) financial calculations to guarantee zero penny loss
 * and eliminate floating-point drift across the ledger.
 */
object CurrencyUtils {

    /**
     * Converts a decimal monetary amount to integer minor-unit cents (e.g. 10.50 -> 1050L).
     */
    fun toCents(amount: Double): Long {
        if (amount.isNaN() || amount.isInfinite()) return 0L
        return (amount * 100.0).roundToLong()
    }

    /**
     * Converts minor-unit integer cents to a standard decimal currency value (e.g. 1050L -> 10.50).
     */
    fun toDecimal(cents: Long): Double {
        return cents / 100.0
    }

    /**
     * Formats integer cents cleanly into standard currency representation (e.g. 1050L -> "$10.50").
     */
    fun formatCents(cents: Long): String {
        val sign = if (cents < 0) "-" else ""
        val absCents = abs(cents)
        return String.format(Locale.US, "%s$%.2f", sign, absCents / 100.0)
    }

    /**
     * Formats a double amount safely via minor units to prevent floating-point display artifacts.
     */
    fun formatAmount(amount: Double): String {
        return formatCents(toCents(amount))
    }

    /**
     * Splits [totalCents] deterministically among [participantCount] participants.
     * The base cents quotient is distributed equally, and any remainder pennies (1 to N-1)
     * are distributed one-by-one to the first `remainder` participants.
     *
     * Guarantee: sum(resulting shares) == totalCents EXACTLY with ZERO lost pennies.
     */
    fun splitEqually(totalCents: Long, participantCount: Int): List<Long> {
        require(participantCount > 0) { "Participant count must be greater than 0" }
        require(totalCents >= 0L) { "Total cents cannot be negative" }
        val baseShare = totalCents / participantCount
        val remainder = (totalCents % participantCount).toInt()
        return List(participantCount) { index ->
            if (index < remainder) baseShare + 1L else baseShare
        }
    }

    /**
     * Convenience method returning decimal split amounts that sum exactly to [totalAmount].
     */
    fun splitEquallyDecimal(totalAmount: Double, participantCount: Int): List<Double> {
        return splitEqually(toCents(totalAmount), participantCount).map { toDecimal(it) }
    }

    /**
     * Validates that splits are non-negative, non-empty, and their minor-unit cents sum
     * exactly matches the total amount's minor-unit cents.
     */
    fun validateSplits(totalAmount: Double, splits: List<Split>): Result<Unit> {
        val totalCents = toCents(totalAmount)
        if (totalCents <= 0L) {
            return Result.failure(IllegalArgumentException("Expense total must be greater than zero"))
        }
        if (splits.isEmpty()) {
            return Result.failure(IllegalArgumentException("Expense must have at least one split participant"))
        }
        val splitsSum = splits.sumOf { toCents(it.amount) }
        if (splitsSum != totalCents) {
            val diff = totalCents - splitsSum
            val diffFormatted = String.format(Locale.US, "$%.2f", abs(diff) / 100.0)
            return Result.failure(
                IllegalArgumentException(
                    "Split sum (${formatCents(splitsSum)}) does not match total (${formatCents(totalCents)}). Off by $diffFormatted."
                )
            )
        }
        if (splits.any { it.amount < 0.0 || it.amount.isNaN() }) {
            return Result.failure(IllegalArgumentException("Split amounts cannot be negative"))
        }
        return Result.success(Unit)
    }
}
