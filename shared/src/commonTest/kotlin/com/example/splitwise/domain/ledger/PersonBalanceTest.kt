package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonBalanceTest {
    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    @Test
    fun netsAcrossTwoGroups_inOppositeDirections() {
        val debts = listOf(
            Debt("sara", "me", usd(1_000), "office"), // Sara owes me $10 in Office
            Debt("me", "sara", usd(300), "trip"), // I owe Sara $3 on the trip
            Debt("david", "me", usd(5_000), "office"), // someone else: not part of it
        )
        assertEquals(
            listOf(PersonBalance(usd(700), listOf(ContextBalance("office", usd(1_000)), ContextBalance("trip", usd(-300))))),
            personBalance("me", "sara", debts),
        )
    }

    @Test
    fun directPlusGroup() {
        val debts = listOf(Debt("me", "sara", usd(500)), Debt("me", "sara", usd(1_200), "office"))
        assertEquals(
            listOf(PersonBalance(usd(-1_700), listOf(ContextBalance(null, usd(-500)), ContextBalance("office", usd(-1_200))))),
            personBalance("me", "sara", debts),
        )
    }

    @Test
    fun currencies_areNeverAdded_oneBalanceEach_byCode() {
        val debts = listOf(
            Debt("sara", "me", usd(1_000), "office"),
            Debt("me", "sara", pkr(41_100), "lahore"),
            Debt("sara", "me", pkr(2_200)),
        )
        assertEquals(
            listOf(
                PersonBalance(pkr(-38_900), listOf(ContextBalance("lahore", pkr(-41_100)), ContextBalance(null, pkr(2_200)))),
                PersonBalance(usd(1_000), listOf(ContextBalance("office", usd(1_000)))),
            ),
            personBalance("me", "sara", debts),
        )
    }

    @Test
    fun settled_isEmpty_butEvenIsNot() {
        assertTrue(personBalance("me", "sara", listOf(Debt("david", "me", usd(100), "office"))).isEmpty())
        assertTrue(personBalance("me", "sara", emptyList()).isEmpty())

        // Owed in one group, owing as much in another: nothing nets out, but both stay open.
        val even = personBalance("me", "sara", listOf(Debt("sara", "me", usd(400), "a"), Debt("me", "sara", usd(400), "b"))).single()
        assertTrue(even.net.isZero)
        assertEquals(2, even.contexts.size)
    }
}
