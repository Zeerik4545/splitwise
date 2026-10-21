package com.example.splitwise.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    @Test
    fun arithmetic_sameCurrency() {
        assertEquals(usd(1500), usd(1000) + usd(500))
        assertEquals(usd(-250), usd(250) - usd(500))
        assertEquals(usd(-7), -usd(7))
        assertTrue(usd(1) > usd(0))
        assertEquals(listOf(usd(1), usd(2), usd(3)), listOf(usd(3), usd(1), usd(2)).sorted())
    }

    @Test
    fun predicates() {
        assertTrue(Money.zero(Currencies.EUR).isZero)
        assertTrue(usd(1).isPositive)
        assertTrue(usd(-1).isNegative)
        assertFalse(usd(0).isPositive)
        assertFalse(usd(0).isNegative)
    }

    @Test
    fun currencyMismatch_throws() {
        val eur = Money(100, Currencies.EUR)
        assertThrows(IllegalArgumentException::class.java) { usd(100) + eur }
        assertThrows(IllegalArgumentException::class.java) { usd(100) - eur }
        assertThrows(IllegalArgumentException::class.java) { usd(100).compareTo(eur) }
    }

    @Test
    fun overflow_throwsInsteadOfWrapping() {
        assertThrows(ArithmeticException::class.java) { usd(Long.MAX_VALUE) + usd(1) }
        assertThrows(ArithmeticException::class.java) { usd(Long.MIN_VALUE) - usd(1) }
        assertThrows(ArithmeticException::class.java) { -usd(Long.MIN_VALUE) }
    }

    @Test
    fun currencies() {
        assertEquals(listOf("USD", "EUR", "GBP", "PKR", "INR", "AED", "SAR"), Currencies.supported.map { it.code })
        assertEquals(Currencies.PKR, Currencies.default) // nothing set it: no device country in unit tests
        assertEquals(Currencies.PKR, Currencies.forCountry("pk"))
        assertEquals(Currencies.AED, Currencies.forCountry("AE"))
        assertEquals(Currencies.EUR, Currencies.forCountry("de"))
        assertNull(Currencies.forCountry("JP")) // unsupported currency
        assertNull(Currencies.forCountry(""))
        assertNull(Currencies.forCountry(null))
        assertNull(Currencies.forCountry("not a country"))
        assertTrue(Currencies.isSupported("PKR"))
        assertFalse(Currencies.isSupported("JPY"))
        assertFalse(Currencies.isSupported("usd"))
        assertEquals(Currencies.INR, Currencies.fromCode("INR"))
        assertNull(Currencies.fromCode("JPY"))
        Currencies.supported.forEach { assertEquals(2, Currencies.minorDigits(it)) }
        assertThrows(IllegalArgumentException::class.java) { Currencies.minorDigits(CurrencyCode("JPY")) }
    }

    @Test
    fun currencyCode_validatesFormat() {
        listOf("", "us", "usd", "USDX", "U1D").forEach { code ->
            assertThrows(IllegalArgumentException::class.java) { CurrencyCode(code) }
        }
        assertEquals("GBP", CurrencyCode("GBP").toString())
    }
}
