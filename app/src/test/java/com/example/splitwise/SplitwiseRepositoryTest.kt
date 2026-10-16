package com.example.splitwise

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitwiseRepositoryTest {

    @Test
    fun repository_initialState_hasMembersAndGroups() {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.members.value.isNotEmpty())
        assertTrue(repo.groups.value.isNotEmpty())
        assertTrue(repo.expenses.value.isNotEmpty())
    }

    @Test
    fun repository_balanceCalculation_isBalancedZeroSum() {
        val repo = DefaultSplitwiseRepository()
        val balances = repo.calculateBalances(null)
        val sum = balances.values.sum()
        // Net sum of all debts and credits across all members in a closed system must equal 0
        assertEquals(0.0, sum, 0.05)
    }

    @Test
    fun repository_simplifiedDebts_reducesTransactions() {
        val repo = DefaultSplitwiseRepository()
        val debts = repo.calculateSimplifiedDebts(null)
        assertTrue("Debts should be generated", debts.isNotEmpty())
        for (debt in debts) {
            assertTrue("Debt amount must be positive", debt.amount > 0.0)
        }
    }

    @Test
    fun repository_addExpense_updatesBalances() {
        val repo = DefaultSplitwiseRepository()
        val initialBal = repo.calculateBalances(null)[repo.currentUser.id] ?: 0.0

        val sarah = repo.members.value.first { it.id == "user_sarah" }
        repo.addExpense(
            title = "Coffee",
            amount = 10.0,
            paidById = repo.currentUser.id,
            splits = listOf(
                Split(repo.currentUser.id, 5.0),
                Split(sarah.id, 5.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )

        val updatedBal = repo.calculateBalances(null)[repo.currentUser.id] ?: 0.0
        // Current user paid $10 and their share was $5, so their net balance should increase by $5
        assertEquals(initialBal + 5.0, updatedBal, 0.05)
    }

    @Test
    fun repository_addSettlement_clearsDebt() {
        val repo = DefaultSplitwiseRepository()
        val sarah = repo.members.value.first { it.id == "user_sarah" }

        val initialBalances = repo.calculateBalances(null)
        val sarahBefore = initialBalances[sarah.id] ?: 0.0

        // Sarah pays $10 to current user
        repo.addSettlement(
            fromMemberId = sarah.id,
            toMemberId = repo.currentUser.id,
            amount = 10.0
        )

        val updatedBalances = repo.calculateBalances(null)
        val sarahAfter = updatedBalances[sarah.id] ?: 0.0
        assertEquals(sarahBefore + 10.0, sarahAfter, 0.05)
    }
}
