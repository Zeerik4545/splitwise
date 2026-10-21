package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class BalanceRouteTest {
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    @Test
    fun stopsSumToTheNetBalance_skipNeutralAndOtherCurrency_oldestFirst() {
        val me = "me"
        val expenses = listOf(
            Expense("rent", "g", "Rent", pkr(30_000), me, listOf(Split(me, pkr(15_000)), Split("hira", pkr(15_000))), timestamp = 1),
            Expense("power", "g", "Electric", pkr(4_500), "hira", listOf(Split(me, pkr(2_250)), Split("hira", pkr(2_250))), timestamp = 2),
            Expense("own", "g", "Own lunch", pkr(900), me, listOf(Split(me, pkr(900))), timestamp = 3), // moves nothing
            Expense("aed", "g", "Taxi", Money(5_000, Currencies.AED), me, listOf(Split("hira", Money(5_000, Currencies.AED))), timestamp = 4),
        )
        val payments = listOf(
            Settlement("p1", "g", "hira", me, pkr(5_000), timestamp = 5), // Hira paid me: I'm owed less
            Settlement("p2", "g", "hira", "bilal", pkr(1_000), timestamp = 6), // not mine
        )

        val route = balanceRoute(expenses, payments, me, Currencies.PKR)

        assertEquals(listOf("rent", "power", "p1"), route.map { it.id })
        assertEquals(listOf(pkr(15_000), pkr(-2_250), pkr(-5_000)), route.map { it.delta })
        assertEquals(pkr(7_750), route.map { it.delta }.reduce(Money::plus))
        assertEquals(listOf("power", "p1"), balanceRoute(expenses, payments, me, Currencies.PKR, limit = 2).map { it.id })
    }
}
