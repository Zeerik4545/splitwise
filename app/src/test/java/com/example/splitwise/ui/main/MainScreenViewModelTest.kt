package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.CurrencySummary
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
    fun viewModel_noBalancesYet_givesOneZeroSummaryInPreferredCurrency() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)
        viewModel.signUp("Maya", "maya@example.com", "password123")
        viewModel.uiState.first { it.currentUser?.name == "Maya" }
        repo.updateDefaultCurrency("GBP").getOrThrow()
        val state = viewModel.uiState.first { it.currentUser?.defaultCurrency == "GBP" }

        val zero = Money.zero(Currencies.GBP)
        assertEquals(listOf(CurrencySummary(zero, zero, zero)), state.summaries)
    }

    @Test
    fun viewModel_summaryIgnoresUnrelatedFinancialEvents() = runTest {
        val repo = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repo)
        val initial = viewModel.uiState.filter { it.isLoaded && it.currentUser?.id == "user_me" }.first()

        // Creators record their own expenses, so the unrelated one is recorded by Sarah.
        repo.signIn("sarah.chen@example.com", "password123")
        // The view model derives state on its own dispatcher: wait for each switch to be observed,
        // otherwise an unchanged final state is never re-emitted and the test can hang.
        viewModel.uiState.first { it.currentUser?.id == "user_sarah" }
        val usd = { minor: Long -> Money(minor, Currencies.USD) }
        repo.addExpense(
            Expense(
                id = newId(),
                groupId = null,
                title = "Unrelated expense",
                total = usd(2_000),
                paidById = "user_sarah",
                splits = listOf(Split("user_sarah", usd(1_000)), Split("user_david", usd(1_000)))
            )
        ).getOrThrow()
        repo.signIn("alex@example.com", "password123")
        val after = viewModel.uiState.filter { it.isLoaded && it.currentUser?.id == "user_me" }.first()

        assertEquals(initial.summaries, after.summaries)
        assertTrue(after.allExpenses.none { it.title == "Unrelated expense" })
    }

    @Test
    fun viewModel_summariesArePerCurrency_neverCombined() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        val state = viewModel.uiState.filter { it.isLoaded && it.currentUser != null }.first()

        assertEquals(listOf(Currencies.PKR, Currencies.USD), state.summaries.map { it.net.currency })
        val pkr = state.summaries.first()
        // Sample data: David paid Rs 9,000 for Alex and himself in the PKR group.
        assertEquals(Money(-450_000, Currencies.PKR), pkr.net)
        assertEquals(Money(450_000, Currencies.PKR), pkr.youOwe)
        assertEquals(Money.zero(Currencies.PKR), pkr.youAreOwed)
        state.summaries.forEach { assertEquals(it.net, it.youAreOwed - it.youOwe) }
        val lahore = state.groups.first { it.group.currency == Currencies.PKR }
        assertEquals(Money(900_000, Currencies.PKR), lahore.totalSpend)
    }
}
