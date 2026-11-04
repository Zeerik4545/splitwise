package com.example.splitwise.domain.split

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * JVM only: the bignum SplitEngine gives exactly what the java.math.BigInteger one did before the move to common
 * code (Phase 1, docs/IOS_PORT.md), including the clamped "remaining" of absurd inputs. [reference] is that code.
 */
class SplitEngineParityTest {

    @Test
    fun sameResultsAsTheBigIntegerEngine() {
        val rnd = Random(20261105L)
        val totals = listOf(-5L, 0L, 1L, 7L, 1000L, Money.MAX_MINOR_UNITS, Long.MAX_VALUE - 1, Long.MAX_VALUE)
        val longs = listOf(Long.MIN_VALUE, Long.MIN_VALUE + 1, -1L, 0L, 1L, Long.MAX_VALUE - 1, Long.MAX_VALUE)
        val ints = listOf(Int.MIN_VALUE, -1, 0, 1, 3_333, 10_000, Int.MAX_VALUE)
        repeat(4_000) {
            val total = if (rnd.nextBoolean()) totals.random(rnd) else rnd.nextLong(1, Long.MAX_VALUE)
            val ids = (1..rnd.nextInt(1, 8)).map { "m${rnd.nextInt(20)}" }.distinct()
            val long = { if (rnd.nextBoolean()) longs.random(rnd) else rnd.nextLong() }
            val int = { if (rnd.nextBoolean()) ints.random(rnd) else rnd.nextInt() }
            val nonNegative = { if (rnd.nextBoolean()) listOf(0, 1, Int.MAX_VALUE).random(rnd) else rnd.nextInt(0, Int.MAX_VALUE) }
            for (method in listOf(
                SplitMethod.Equal(ids),
                SplitMethod.Exact(ids.associateWith { long() }),
                SplitMethod.Exact(ids.dropLast(1).associateWith { rnd.nextLong(0, 1 + (total / ids.size).coerceAtLeast(0)) }
                    .let { it + (ids.last() to total - it.values.sum()) }),
                SplitMethod.Percentage(ids.associateWith { int() }),
                SplitMethod.Shares(ids.associateWith { nonNegative() }),
            )) {
                val money = Money(total, Currencies.USD)
                assertEquals(reference(money, method), SplitEngine.allocate(money, method), "$total $method")
            }
        }
    }

    // SplitEngine.allocate as it was on java.math.BigInteger (app/src/main/.../domain/split/SplitEngine.kt before Phase 1).
    private fun reference(total: Money, method: SplitMethod): SplitResult {
        val t = total.minorUnits
        if (t <= 0L) return SplitResult.Invalid(Reason.TOTAL_NOT_POSITIVE, t)
        val weights: Map<String, Long> = when (method) {
            is SplitMethod.Equal -> {
                if (method.participantIds.isEmpty()) return SplitResult.Invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.participantIds.toSet().size != method.participantIds.size) {
                    return SplitResult.Invalid(Reason.DUPLICATE_PARTICIPANT, t)
                }
                method.participantIds.associateWith { 1L }
            }
            is SplitMethod.Exact -> {
                val remaining = (big(t) - method.amountsMinor.values.sumOf { big(it) }).clampToLong()
                if (method.amountsMinor.isEmpty()) return SplitResult.Invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.amountsMinor.values.any { it < 0 }) return SplitResult.Invalid(Reason.NEGATIVE_VALUE, remaining)
                if (remaining != 0L) return SplitResult.Invalid(Reason.EXACT_SUM_MISMATCH, remaining)
                return SplitResult.Allocated(
                    method.amountsMinor.toSortedMap().map { (id, amount) -> Share(id, Money(amount, total.currency)) }
                )
            }
            is SplitMethod.Percentage -> {
                val sumBp = method.basisPoints.values.sumOf { it.toLong() }
                val (q, r) = (big(t) * big(sumBp)).divideAndRemainder(big(SplitEngine.FULL_BASIS_POINTS.toLong()))
                val allocated = if (r.signum() < 0) q - BigInteger.ONE else q
                val remaining = (big(t) - allocated).clampToLong()
                if (method.basisPoints.isEmpty()) return SplitResult.Invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.basisPoints.values.any { it < 0 }) return SplitResult.Invalid(Reason.NEGATIVE_VALUE, remaining)
                if (sumBp != SplitEngine.FULL_BASIS_POINTS.toLong()) return SplitResult.Invalid(Reason.PERCENT_NOT_100, remaining)
                method.basisPoints.mapValues { it.value.toLong() }
            }
            is SplitMethod.Shares -> {
                if (method.weights.isEmpty()) return SplitResult.Invalid(Reason.EMPTY_PARTICIPANTS, t)
                if (method.weights.values.any { it < 0 }) return SplitResult.Invalid(Reason.NEGATIVE_VALUE, t)
                if (method.weights.values.all { it == 0 }) return SplitResult.Invalid(Reason.ALL_SHARES_ZERO, t)
                method.weights.mapValues { it.value.toLong() }
            }
        }
        val sorted = weights.toSortedMap()
        val weightSum = big(sorted.values.sum())
        val amounts = sorted.mapValuesTo(LinkedHashMap()) { (_, w) -> (big(t) * big(w) / weightSum).toLong() }
        var leftover = t - amounts.values.sum()
        for ((id, w) in sorted) {
            if (leftover == 0L) break
            if (w > 0) {
                amounts[id] = amounts.getValue(id) + 1
                leftover--
            }
        }
        return SplitResult.Allocated(amounts.map { (id, amount) -> Share(id, Money(amount, total.currency)) })
    }

    private fun big(v: Long): BigInteger = BigInteger.valueOf(v)

    private fun BigInteger.clampToLong(): Long = max(big(Long.MIN_VALUE)).min(big(Long.MAX_VALUE)).toLong()
}

private typealias Reason = SplitResult.Invalid.Reason
