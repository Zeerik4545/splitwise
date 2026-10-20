package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
    @Test
    fun viewModel_initialUiState_containsGroupsAndSummary() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)
        val state = viewModel.uiState.filter { it.friends.isNotEmpty() }.first()

        assertNotNull(state.currentUser)
        assertEquals("user_me", state.currentUser?.id)
        assertTrue(state.friends.isNotEmpty())
    }

    @Test
    fun viewModel_exposesRepositorySyncState_andMarksStateLoaded() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)

        assertEquals(repo.syncState.value, viewModel.syncState.value)
        assertTrue(viewModel.uiState.filter { it.isLoaded }.first().groups.isNotEmpty())
    }

    @Test
    fun viewModel_multiTenantIsolation_newUserDoesNotSeeOtherUsersOrGroups() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)

        // Sign up as a fresh user
        viewModel.signUp("Maya", "maya@example.com", "password123")
        val state = viewModel.uiState.filter { it.currentUser?.name == "Maya" }.first()

        // Maya has not joined any groups yet and has not added any friends
        assertTrue("Maya should not see other users' groups", state.groups.isEmpty())
        assertTrue("Maya should not see other users as friends", state.friends.isEmpty())
        assertTrue("Maya should not see other users' expenses", state.allExpenses.isEmpty())
        assertTrue("Maya should not have debts from others", state.overallDebts.isEmpty())
    }

    @Test
    fun viewModel_summaryIgnoresUnrelatedFinancialEvents() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)
        val initial = viewModel.uiState.filter { it.currentUser != null }.first()

        repo.addExpense(
            title = "Unrelated expense",
            amount = 20.0,
            paidById = "user_sarah",
            splits = listOf(
                Split(memberId = "user_sarah", amount = 10.0),
                Split(memberId = "user_david", amount = 10.0)
            ),
            category = ExpenseCategory.OTHER,
            groupId = null
        )
        yield()

        assertEquals(initial.summary, viewModel.uiState.value.summary)
        assertTrue(viewModel.uiState.value.allExpenses.none { it.title == "Unrelated expense" })
    }
}
