package com.example.splitwise.domain.split

import com.example.splitwise.domain.money.Money
import com.ionspin.kotlin.bignum.integer.BigInteger

/** How an expense total is divided among members. Keys / ids are member ids. */
sealed interface SplitMethod {
    /** Everyone in [participantIds] pays the same, ±1 minor unit. */
    data class Equal(val participantIds: List<String>) : SplitMethod

    /** Each member pays exactly the given minor units; they must sum to the total. Zero is allowed. */
    data class Exact(val amountsMinor: Map<String, Long>) : SplitMethod

    /** Basis points per member (100% = 10_000); must total exactly 10_000. Zero is allowed. */
    data class Percentage(val basisPoints: Map<String, Int>) : SplitMethod

    /** Non-negative integer weights; at least one must be positive. */
    data class Shares(val weights: Map<String, Int>) : SplitMethod
}

/** One member's part of a split, in the total's currency. */
data class Share(val memberId: String, val amount: Money)

sealed interface SplitResult {
    /** Shares in ascending memberId order; amounts are non-negative and sum exactly to the total. */
    data class Allocated(val shares: List<Share>) : SplitResult

    /**
     * The split can't be allocated. [remainingMinor] is total − allocated, for a live
     * "left to assign" hint (negative when over-allocated):
     * - [SplitMethod.Exact]: total − Σ amounts.
     * - [SplitMethod.Percentage]: total − ⌊total × Σbp / 10_000⌋.
     * - Otherwise (nothing allocatable): the total.
     */
    data class Invalid(val reason: Reason, val remainingMinor: Long) : SplitResult {
        enum class Reason {
            TOTAL_NOT_POSITIVE,
            EMPTY_PARTICIPANTS,
            DUPLICATE_PARTICIPANT,
            NEGATIVE_VALUE,
            EXACT_SUM_MISMATCH,
            PERCENT_NOT_100,
            ALL_SHARES_ZERO,
        }
    }
}

/**
 * Divides a [Money] total into exact per-member shares. Pure integer math, no floating point.
 *
 * Remainder policy (Equal, Percentage, Shares): each member first gets the floor of their
 * exact portion. The leftover minor units (always fewer than the number of members with a
 * non-zero weight) go one each to members with a non-zero weight, in ascending memberId
 * order (plain [String] comparison). The result therefore depends only on the set of
 * members and their weights, never on input order, and is identical on every device.
 *
 * Every input member appears in the output exactly once (zero-weight members get zero),
 * sorted by ascending memberId.
 */
object SplitEngine {

    const val FULL_BASIS_POINTS: Int = 10_000

    fun allocate(total: Money, method: SplitMethod): SplitResult {
        val t = total.minorUnits
        if (t <= 0L) return invalid(Reason.TOTAL_NOT_POSITIVE, t)
        val weights: Map<String, Long> = when (method) {
            is SplitMethod.Equal -> {
                if (method.participantIds.isEmpty()) return invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.participantIds.toSet().size != method.participantIds.size) {
                    return invalid(Reason.DUPLICATE_PARTICIPANT, t)
                }
                method.participantIds.associateWith { 1L }
            }
            is SplitMethod.Exact -> {
                val remaining = method.amountsMinor.values.fold(big(t)) { left, amount -> left - big(amount) }.clampToLong()
                if (method.amountsMinor.isEmpty()) return invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.amountsMinor.values.any { it < 0 }) return invalid(Reason.NEGATIVE_VALUE, remaining)
                if (remaining != 0L) return invalid(Reason.EXACT_SUM_MISMATCH, remaining)
                return SplitResult.Allocated(
                    method.amountsMinor.entries.sortedBy { it.key }.map { (id, amount) -> Share(id, Money(amount, total.currency)) }
                )
            }
            is SplitMethod.Percentage -> {
                val sumBp = method.basisPoints.values.sumOf { it.toLong() }
                val allocated = floorDiv(big(t) * big(sumBp), big(FULL_BASIS_POINTS.toLong()))
                val remaining = (big(t) - allocated).clampToLong()
                if (method.basisPoints.isEmpty()) return invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.basisPoints.values.any { it < 0 }) return invalid(Reason.NEGATIVE_VALUE, remaining)
                if (sumBp != FULL_BASIS_POINTS.toLong()) return invalid(Reason.PERCENT_NOT_100, remaining)
                method.basisPoints.mapValues { it.value.toLong() }
            }
            is SplitMethod.Shares -> {
                if (method.weights.isEmpty()) return invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.weights.values.any { it < 0 }) return invalid(Reason.NEGATIVE_VALUE, t)
                if (method.weights.values.all { it == 0 }) return invalid(Reason.ALL_SHARES_ZERO, t)
                method.weights.mapValues { it.value.toLong() }
            }
        }
        return SplitResult.Allocated(distribute(total, weights))
    }

    /** Floor of each weighted portion, then leftover units one each in ascending id order. */
    private fun distribute(total: Money, weights: Map<String, Long>): List<Share> {
        val sorted = weights.entries.sortedBy { it.key }.associate { it.key to it.value }
        val weightSum = big(sorted.values.sum())
        val amounts = sorted.mapValuesTo(LinkedHashMap()) { (_, w) ->
            // total × w can exceed Long (e.g. 1e11 × Int.MAX), hence BigInteger.
            (big(total.minorUnits) * big(w) / weightSum).longValue()
        }
        var leftover = total.minorUnits - amounts.values.sum()
        for ((id, w) in sorted) {
            if (leftover == 0L) break
            if (w > 0) {
                amounts[id] = amounts.getValue(id) + 1
                leftover--
            }
        }
        check(leftover == 0L) { "Remainder not fully distributed" }
        return amounts.map { (id, amount) -> Share(id, Money(amount, total.currency)) }
    }

    private fun invalid(reason: Reason, remaining: Long) = SplitResult.Invalid(reason, remaining)

    private fun big(v: Long): BigInteger = BigInteger.fromLong(v)

    /** ⌊a / b⌋ for b > 0, whichever way the library rounds a negative quotient. */
    private fun floorDiv(a: BigInteger, b: BigInteger): BigInteger {
        val q = a / b
        return if (q * b > a) q - BigInteger.ONE else q
    }

    private fun BigInteger.clampToLong(): Long = when {
        this > big(Long.MAX_VALUE) -> Long.MAX_VALUE
        this < big(Long.MIN_VALUE) -> Long.MIN_VALUE
        else -> longValue()
    }
}

private typealias Reason = SplitResult.Invalid.Reason
