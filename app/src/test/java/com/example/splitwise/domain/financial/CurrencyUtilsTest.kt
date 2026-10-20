package com.example.splitwise.domain.financial

import com.example.splitwise.data.model.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyUtilsTest {

    @Test
    fun toCents_eliminatesFloatingPointDrift() {
        // Classic IEEE-754 floating point issue: 0.1 + 0.2 = 0.30000000000000004
        val sum = 0.1 + 0.2
        assertEquals(30L, CurrencyUtils.toCents(sum))
        assertEquals(1050L, CurrencyUtils.toCents(10.50))
        assertEquals(1L, CurrencyUtils.toCents(0.01))
        assertEquals(0L, CurrencyUtils.toCents(0.00))
        assertEquals(-250L, CurrencyUtils.toCents(-2.50))
    }

    @Test
    fun toDecimal_exactConversion() {
        assertEquals(10.50, CurrencyUtils.toDecimal(1050L), 0.0)
        assertEquals(0.01, CurrencyUtils.toDecimal(1L), 0.0)
        assertEquals(-2.50, CurrencyUtils.toDecimal(-250L), 0.0)
    }

    @Test
    fun splitEqually_preservesEverySinglePenny() {
        // $10.00 among 3 people: 1000 cents / 3 -> 334, 333, 333 (sum: 1000)
        val threeWayShares = CurrencyUtils.splitEqually(1000L, 3)
        assertEquals(listOf(334L, 333L, 333L), threeWayShares)
        assertEquals(1000L, threeWayShares.sum())

        // $100.00 among 7 people: 10000 cents / 7 -> 1428 base, 4 remainder
        val sevenWayShares = CurrencyUtils.splitEqually(10000L, 7)
        assertEquals(listOf(1429L, 1429L, 1429L, 1429L, 1428L, 1428L, 1428L), sevenWayShares)
        assertEquals(10000L, sevenWayShares.sum())

        // 1 cent split 3 ways: 1 cent distributed to first participant
        val oneCentShares = CurrencyUtils.splitEqually(1L, 3)
        assertEquals(listOf(1L, 0L, 0L), oneCentShares)
        assertEquals(1L, oneCentShares.sum())
    }

    @Test
    fun splitEquallyDecimal_sumsToTotalAmount() {
        val splits = CurrencyUtils.splitEquallyDecimal(10.0, 3)
        assertEquals(listOf(3.34, 3.33, 3.33), splits)
        assertEquals(1000L, splits.sumOf { CurrencyUtils.toCents(it) })
    }

    @Test
    fun validateSplits_acceptsExactSum() {
        val splits = listOf(
            Split("user_1", 3.34),
            Split("user_2", 3.33),
            Split("user_3", 3.33)
        )
        val result = CurrencyUtils.validateSplits(10.0, splits)
        assertTrue(result.isSuccess)
    }

    @Test
    fun validateSplits_rejectsMismatchedSum() {
        val splits = listOf(
            Split("user_1", 3.33),
            Split("user_2", 3.33),
            Split("user_3", 3.33)
        ) // sum is 9.99, missing 1 cent
        val result = CurrencyUtils.validateSplits(10.0, splits)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Off by") == true)
    }

    @Test
    fun validateSplits_rejectsNegativeOrZero() {
        val negativeSplit = listOf(Split("u1", -5.0), Split("u2", 15.0))
        assertFalse(CurrencyUtils.validateSplits(10.0, negativeSplit).isSuccess)

        val zeroTotal = listOf(Split("u1", 0.0))
        assertFalse(CurrencyUtils.validateSplits(0.0, zeroTotal).isSuccess)
    }

    @Test
    fun formatCents_formatsProperly() {
        assertEquals("$10.50", CurrencyUtils.formatCents(1050L))
        assertEquals("$0.05", CurrencyUtils.formatCents(5L))
        assertEquals("$0.00", CurrencyUtils.formatCents(0L))
        assertEquals("-$15.20", CurrencyUtils.formatCents(-1520L))
    }
}
