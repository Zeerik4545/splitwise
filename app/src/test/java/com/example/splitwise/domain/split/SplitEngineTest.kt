package com.example.splitwise.domain.split

import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.split.SplitResult.Invalid.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Random

class SplitEngineTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    private fun allocated(total: Long, method: SplitMethod): Map<String, Long> {
        val result = SplitEngine.allocate(usd(total), method)
        if (result !is SplitResult.Allocated) fail("Expected Allocated, got $result")
        result as SplitResult.Allocated
        assertTrue(result.shares.all { it.amount.currency == Currencies.USD && !it.amount.isNegative })
        assertEquals(total, result.shares.sumOf { it.amount.minorUnits })
        assertEquals(result.shares.map { it.memberId }.sorted(), result.shares.map { it.memberId })
        return result.shares.associate { it.memberId to it.amount.minorUnits }
    }

    private fun assertInvalid(reason: Reason, remaining: Long, total: Long, method: SplitMethod) =
        assertEquals(SplitResult.Invalid(reason, remaining), SplitEngine.allocate(usd(total), method))

    @Test
    fun equal_remainderGoesToLowestIdsRegardlessOfInputOrder() {
        val expected = mapOf("a" to 334L, "b" to 333L, "c" to 333L)
        assertEquals(expected, allocated(1000, SplitMethod.Equal(listOf("a", "b", "c"))))
        assertEquals(expected, allocated(1000, SplitMethod.Equal(listOf("c", "a", "b"))))
        assertEquals(
            mapOf("u1" to 1429L, "u2" to 1429L, "u3" to 1429L, "u4" to 1429L, "u5" to 1428L, "u6" to 1428L, "u7" to 1428L),
            allocated(10000, SplitMethod.Equal((7 downTo 1).map { "u$it" })),
        )
        assertEquals(mapOf("x" to 1L, "y" to 0L, "z" to 0L), allocated(1, SplitMethod.Equal(listOf("z", "y", "x"))))
    }

    @Test
    fun exact_happyPath() {
        assertEquals(
            mapOf("a" to 700L, "b" to 0L, "c" to 300L),
            allocated(1000, SplitMethod.Exact(mapOf("c" to 300L, "a" to 700L, "b" to 0L))),
        )
    }

    @Test
    fun percentage_happyPathAndRemainder() {
        // 1000 × 33.33% = 333.3 → 333 each, leftover 1 → "a"
        assertEquals(
            mapOf("a" to 334L, "b" to 333L, "c" to 333L),
            allocated(1000, SplitMethod.Percentage(mapOf("c" to 3333, "b" to 3333, "a" to 3334))),
        )
        // zero-percent member never receives a remainder unit
        assertEquals(
            mapOf("a" to 0L, "b" to 2L, "c" to 1L),
            allocated(3, SplitMethod.Percentage(mapOf("a" to 0, "b" to 5000, "c" to 5000))),
        )
        assertEquals(mapOf("solo" to 999L), allocated(999, SplitMethod.Percentage(mapOf("solo" to 10_000))))
    }

    @Test
    fun shares_happyPathAndRemainder() {
        assertEquals(
            mapOf("a" to 500L, "b" to 250L, "c" to 250L),
            allocated(1000, SplitMethod.Shares(mapOf("a" to 2, "b" to 1, "c" to 1))),
        )
        // 100 / 3 shares → 33 each + 1 leftover to lowest non-zero id ("b"; "a" has weight 0)
        assertEquals(
            mapOf("a" to 0L, "b" to 34L, "c" to 33L, "d" to 33L),
            allocated(100, SplitMethod.Shares(mapOf("d" to 1, "a" to 0, "c" to 1, "b" to 1))),
        )
        // total × weight overflows Long; must still be exact
        val big = allocated(Money.MAX_MINOR_UNITS, SplitMethod.Shares(mapOf("a" to Int.MAX_VALUE, "b" to Int.MAX_VALUE)))
        assertEquals(Money.MAX_MINOR_UNITS / 2, big.getValue("a"))
    }

    @Test
    fun invalid_reasonsAndRemaining() {
        assertInvalid(Reason.TOTAL_NOT_POSITIVE, 0, 0, SplitMethod.Equal(listOf("a")))
        assertInvalid(Reason.TOTAL_NOT_POSITIVE, -5, -5, SplitMethod.Shares(mapOf("a" to 1)))

        assertInvalid(Reason.EMPTY_PARTICIPANTS, 1000, 1000, SplitMethod.Equal(emptyList()))
        assertInvalid(Reason.EMPTY_PARTICIPANTS, 1000, 1000, SplitMethod.Exact(emptyMap()))
        assertInvalid(Reason.EMPTY_PARTICIPANTS, 1000, 1000, SplitMethod.Percentage(emptyMap()))
        assertInvalid(Reason.EMPTY_PARTICIPANTS, 1000, 1000, SplitMethod.Shares(emptyMap()))
        assertInvalid(Reason.DUPLICATE_PARTICIPANT, 1000, 1000, SplitMethod.Equal(listOf("a", "b", "a")))

        assertInvalid(Reason.NEGATIVE_VALUE, 1000, 1000, SplitMethod.Exact(mapOf("a" to -100L, "b" to 100L)))
        assertInvalid(Reason.NEGATIVE_VALUE, 0, 1000, SplitMethod.Percentage(mapOf("a" to -5000, "b" to 15_000)))
        assertInvalid(Reason.NEGATIVE_VALUE, 1000, 1000, SplitMethod.Shares(mapOf("a" to -1, "b" to 2)))

        assertInvalid(Reason.EXACT_SUM_MISMATCH, 1, 1000, SplitMethod.Exact(mapOf("a" to 333L, "b" to 333L, "c" to 333L)))
        assertInvalid(Reason.EXACT_SUM_MISMATCH, -200, 1000, SplitMethod.Exact(mapOf("a" to 600L, "b" to 600L)))
        assertInvalid(
            Reason.EXACT_SUM_MISMATCH, Long.MIN_VALUE, 1000,
            SplitMethod.Exact(mapOf("a" to Long.MAX_VALUE, "b" to Long.MAX_VALUE)),
        )

        assertInvalid(Reason.PERCENT_NOT_100, 500, 1000, SplitMethod.Percentage(mapOf("a" to 5000)))
        assertInvalid(Reason.PERCENT_NOT_100, -100, 1000, SplitMethod.Percentage(mapOf("a" to 6000, "b" to 5000)))
        assertInvalid(Reason.PERCENT_NOT_100, 1, 1000, SplitMethod.Percentage(mapOf("a" to 9999)))

        assertInvalid(Reason.ALL_SHARES_ZERO, 1000, 1000, SplitMethod.Shares(mapOf("a" to 0, "b" to 0)))
    }

    @Test
    fun property_exactNonNegativeAndOrderIndependent() {
        val rnd = Random(20261020L)
        repeat(1_500) {
            val total = when (rnd.nextInt(4)) {
                0 -> 1L + rnd.nextInt(20)
                1 -> 1L + rnd.nextInt(100_000)
                2 -> 1L + (rnd.nextLong() and Long.MAX_VALUE) % Money.MAX_MINOR_UNITS
                else -> Money.MAX_MINOR_UNITS - rnd.nextInt(1000)
            }
            val ids = (1..(1 + rnd.nextInt(25))).map { "m${rnd.nextInt(1_000_000)}" }.distinct()
            val shuffled = ids.shuffled(kotlin.random.Random(rnd.nextLong()))

            val methods = listOf(
                SplitMethod.Equal(ids) to SplitMethod.Equal(shuffled),
                exactFor(total, ids, rnd).let { it to SplitMethod.Exact(it.amountsMinor.reorder(shuffled)) },
                percentFor(ids, rnd).let { it to SplitMethod.Percentage(it.basisPoints.reorder(shuffled)) },
                sharesFor(ids, rnd).let { it to SplitMethod.Shares(it.weights.reorder(shuffled)) },
            )
            for ((method, reordered) in methods) {
                val a = allocated(total, method)
                assertEquals(ids.toSet(), a.keys)
                assertEquals(SplitEngine.allocate(usd(total), method), SplitEngine.allocate(usd(total), reordered))
                if (method is SplitMethod.Equal) {
                    assertTrue(a.values.max() - a.values.min() <= 1)
                }
            }
        }
    }

    private fun <V> Map<String, V>.reorder(order: List<String>): Map<String, V> =
        order.associateWithTo(LinkedHashMap()) { getValue(it) }

    private fun exactFor(total: Long, ids: List<String>, rnd: Random): SplitMethod.Exact {
        var left = total
        val amounts = ids.dropLast(1).associateWith { _ ->
            ((rnd.nextLong() and Long.MAX_VALUE) % (left + 1)).also { left -= it }
        }
        return SplitMethod.Exact(amounts + (ids.last() to left))
    }

    private fun percentFor(ids: List<String>, rnd: Random): SplitMethod.Percentage {
        var left = SplitEngine.FULL_BASIS_POINTS
        val bp = ids.dropLast(1).associateWith { _ -> rnd.nextInt(left + 1).also { left -= it } }
        return SplitMethod.Percentage(bp + (ids.last() to left))
    }

    private fun sharesFor(ids: List<String>, rnd: Random): SplitMethod.Shares {
        val weights = ids.associateWith { if (rnd.nextInt(4) == 0) 0 else 1 + rnd.nextInt(if (rnd.nextBoolean()) 10 else Int.MAX_VALUE - 1) }
        return SplitMethod.Shares(if (weights.values.all { it == 0 }) weights + (ids.first() to 1) else weights)
    }
}
