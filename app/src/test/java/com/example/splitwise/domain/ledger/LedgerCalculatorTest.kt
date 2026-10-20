package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerCalculatorTest {
    private val calculator = LedgerCalculator()

    @Test
    fun balancesRemainZeroSum() {
        val expense = Expense(
            id = "expense",
            groupId = "group",
            title = "Dinner",
            totalAmount = 30.0,
            paidById = "a",
            splits = listOf(Split("a", 10.0), Split("b", 10.0), Split("c", 10.0)),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )

        val balances = calculator.calculateBalances(
            memberIds = listOf("a", "b", "c"),
            expenses = listOf(expense),
            settlements = emptyList(),
            groupId = "group"
        )

        assertEquals(0.0, balances.values.sum(), 0.001)
        assertEquals(20.0, balances["a"] ?: 0.0, 0.001)
        assertEquals(-10.0, balances["b"] ?: 0.0, 0.001)
    }

    @Test
    fun threeWayFractionalPennySplit_maintainsStrictZeroSum() {
        // $10.00 split 3 ways: A paid $10.00; splits: A: $3.34, B: $3.33, C: $3.33
        val expense = Expense(
            id = "exp_split_3",
            groupId = "group_3",
            title = "Lunch",
            totalAmount = 10.0,
            paidById = "a",
            splits = listOf(Split("a", 3.34), Split("b", 3.33), Split("c", 3.33)),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )

        val balancesCents = calculator.calculateBalancesInCents(
            memberIds = listOf("a", "b", "c"),
            expenses = listOf(expense),
            settlements = emptyList(),
            groupId = "group_3"
        )

        // Strict 64-bit integer zero-sum guarantee
        assertEquals(0L, balancesCents.values.sum())
        assertEquals(666L, balancesCents["a"])
        assertEquals(-333L, balancesCents["b"])
        assertEquals(-333L, balancesCents["c"])

        val debts = calculator.calculateSimplifiedDebts(
            memberIds = listOf("a", "b", "c"),
            expenses = listOf(expense),
            settlements = emptyList(),
            groupId = "group_3"
        )

        assertEquals(2, debts.size)
        assertEquals("b", debts[0].fromMemberId)
        assertEquals("a", debts[0].toMemberId)
        assertEquals(3.33, debts[0].amount, 0.0)
        assertEquals("c", debts[1].fromMemberId)
        assertEquals("a", debts[1].toMemberId)
        assertEquals(3.33, debts[1].amount, 0.0)

        // Now B and C settle up
        val settlementB = Settlement(id = "s_b", groupId = "group_3", fromMemberId = "b", toMemberId = "a", amount = 3.33)
        val settlementC = Settlement(id = "s_c", groupId = "group_3", fromMemberId = "c", toMemberId = "a", amount = 3.33)

        val settledBalances = calculator.calculateBalancesInCents(
            memberIds = listOf("a", "b", "c"),
            expenses = listOf(expense),
            settlements = listOf(settlementB, settlementC),
            groupId = "group_3"
        )

        assertEquals(0L, settledBalances["a"])
        assertEquals(0L, settledBalances["b"])
        assertEquals(0L, settledBalances["c"])
        assertEquals(0L, settledBalances.values.sum())
    }

    @Test
    fun directBalanceExcludesGroupActivity() {
        val directExpense = expense(id = "direct", groupId = null)
        val groupExpense = expense(id = "group", groupId = "shared-group")

        val balance = calculator.calculateDirectBalance(
            currentUserId = "me",
            friendId = "friend",
            expenses = listOf(directExpense, groupExpense),
            settlements = emptyList()
        )

        assertEquals(5.0, balance, 0.001)
    }

    @Test
    fun simplifiedDebtsAreDeterministicAndPositive() {
        val expense = Expense(
            id = "expense",
            groupId = "group",
            title = "Dinner",
            totalAmount = 30.0,
            paidById = "a",
            splits = listOf(Split("a", 10.0), Split("b", 10.0), Split("c", 10.0)),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )

        val first = calculator.calculateSimplifiedDebts(
            memberIds = listOf("c", "b", "a"),
            expenses = listOf(expense),
            settlements = emptyList(),
            groupId = "group"
        )
        val second = calculator.calculateSimplifiedDebts(
            memberIds = listOf("a", "b", "c"),
            expenses = listOf(expense),
            settlements = emptyList(),
            groupId = "group"
        )

        assertEquals(first, second)
        assertTrue(first.all { it.amount > 0.0 })
    }

    private fun expense(id: String, groupId: String?) = Expense(
        id = id,
        groupId = groupId,
        title = "Coffee",
        totalAmount = 10.0,
        paidById = "me",
        splits = listOf(Split("me", 5.0), Split("friend", 5.0)),
        category = ExpenseCategory.FOOD_AND_DRINKS
    )
}
