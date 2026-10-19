package com.example.splitwise

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitwiseRepositoryTest {

    @Test
    fun repository_initialState_hasMembersAndGroups() {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.members.value.isNotEmpty())
        assertTrue(repo.groups.value.isNotEmpty())
        assertTrue(repo.expenses.value.isNotEmpty())
        assertNotNull(repo.currentUser.value)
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
        val currentUserId = repo.currentUser.value!!.id
        val initialBal = repo.calculateBalances(null)[currentUserId] ?: 0.0

        val sarah = repo.members.value.first { it.id == "user_sarah" }
        repo.addExpense(
            title = "Coffee",
            amount = 10.0,
            paidById = currentUserId,
            splits = listOf(
                Split(currentUserId, 5.0),
                Split(sarah.id, 5.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )

        val updatedBal = repo.calculateBalances(null)[currentUserId] ?: 0.0
        // Current user paid $10 and their share was $5, so their net balance should increase by $5
        assertEquals(initialBal + 5.0, updatedBal, 0.05)
    }

    @Test
    fun repository_directFriendExpense_calculatesFriendBalance() {
        val repo = DefaultSplitwiseRepository()
        val currentUserId = repo.currentUser.value!!.id
        val sarah = repo.members.value.first { it.id == "user_sarah" }

        val initialFriendBal = repo.getFriendDirectBalance(sarah.id)

        // User pays $30 for lunch with Sarah 50/50
        repo.addExpense(
            title = "Lunch at Sweetgreen",
            amount = 30.0,
            paidById = currentUserId,
            splits = listOf(
                Split(currentUserId, 15.0),
                Split(sarah.id, 15.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            groupId = null // Direct friend expense!
        )

        val updatedFriendBal = repo.getFriendDirectBalance(sarah.id)
        // Sarah owes $15 more
        assertEquals(initialFriendBal + 15.0, updatedFriendBal, 0.05)
    }

    @Test
    fun repository_signUpAndAuthFlow() {
        val repo = DefaultSplitwiseRepository()
        val newUser = repo.signUp(name = "Jordan Lee", email = "jordan@example.com")
        assertEquals(newUser.id, repo.currentUser.value?.id)
        assertEquals("Jordan Lee", repo.currentUser.value?.name)

        repo.signOut()
        assertNull(repo.currentUser.value)

        val success = repo.signIn("jordan@example.com")
        assertTrue(success)
        assertEquals(newUser.id, repo.currentUser.value?.id)
    }

    @Test
    fun repository_addFriendByEmail_existingUser_addsToFriends() {
        val repo = DefaultSplitwiseRepository()
        val userMe = repo.currentUser.value!!

        // Sign in as a brand-new user with no friends
        val newUser = repo.signUp(name = "Zack", email = "zack@example.com")
        assertTrue(newUser.friendIds.isEmpty())

        // Add Alex (alex@example.com) by email
        val result = repo.addFriendByEmail("alex@example.com")
        assertTrue(result is com.example.splitwise.data.AddFriendResult.Success)
        val successResult = result as com.example.splitwise.data.AddFriendResult.Success
        assertEquals("user_me", successResult.friend.id)
        assertTrue(repo.currentUser.value!!.friendIds.contains("user_me"))
    }

    @Test
    fun repository_addFriendByEmail_self_returnsCannotAddSelf() {
        val repo = DefaultSplitwiseRepository()
        val result = repo.addFriendByEmail(repo.currentUser.value!!.email)
        assertTrue(result is com.example.splitwise.data.AddFriendResult.CannotAddSelf)
    }

    @Test
    fun repository_addFriendByEmail_alreadyFriends_returnsAlreadyFriends() {
        val repo = DefaultSplitwiseRepository()
        val result = repo.addFriendByEmail("sarah.chen@example.com")
        assertTrue(result is com.example.splitwise.data.AddFriendResult.AlreadyFriends)
    }
}
