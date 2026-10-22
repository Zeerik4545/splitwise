package com.example.splitwise.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class SmallCurrencyTest {

    /** The text and the parts set smaller. */
    private fun small(amount: String): Pair<String, List<String>> {
        val text = smallCurrency(amount)
        return text.text to text.spanStyles.map { text.text.substring(it.start, it.end) }
    }

    @Test
    fun onlyTheCurrencyShrinks() {
        assertEquals("+PKR 411.00" to listOf("PKR"), small("+PKR 411.00"))
        assertEquals("-$10.50" to listOf("$"), small("-$10.50"))
        assertEquals("10,50 €" to listOf("€"), small("10,50 €"))
        assertEquals("1,234.00" to emptyList<String>(), small("1,234.00"))
    }
}
