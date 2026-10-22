package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupSpendingTest {
    private fun eur(minor: Long) = Money(minor, Currencies.EUR)
    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    @Test
    fun paidSpentAndNet_perCurrency_groupCurrencyFirst_withIdleMembers() {
        val expenses = listOf(
            // Gus pays €90 for three.
            Expense("dinner", "g", "Dinner", eur(9_000), "gus", listOf(Split("gus", eur(3_000)), Split("me", eur(3_000)), Split("amina", eur(3_000)))),
            // I pay €20, mine alone: spent, but it moves nobody's balance.
            Expense("own", "g", "Own", eur(2_000), "me", listOf(Split("me", eur(2_000)))),
            Expense("gone", "g", "Deleted", eur(50_000), "amina", listOf(Split("me", eur(50_000))), deleted = true),
            // A stray dollar expense stays in its own currency.
            Expense("taxi", "g", "Taxi", usd(1_000), "amina", listOf(Split("me", usd(1_000)))),
        )
        // I pay Gus back €30: my net moves, not what anyone paid or spent.
        val payments = listOf(Settlement("p", "g", "me", "gus", eur(3_000)))

        val (inEur, inUsd) = groupSpending(expenses, payments, Currencies.EUR, listOf("me", "gus", "amina", "hana"))

        assertEquals(eur(11_000), inEur.total)
        assertEquals(
            listOf(
                MemberSpending("me", paid = eur(2_000), spent = eur(5_000), net = eur(0)),
                MemberSpending("amina", paid = eur(0), spent = eur(3_000), net = eur(-3_000)),
                MemberSpending("gus", paid = eur(9_000), spent = eur(3_000), net = eur(3_000)),
                MemberSpending("hana", paid = eur(0), spent = eur(0), net = eur(0)), // in the group, nothing yet
            ),
            inEur.members,
        )
        assertEquals(usd(1_000), inUsd.total)
        assertEquals(listOf("me", "amina"), inUsd.members.map { it.memberId }) // only who took part
        assertEquals(usd(1_000), inUsd.members.single { it.memberId == "amina" }.net)
    }
}
