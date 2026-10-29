package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.ContextBalance
import com.example.splitwise.domain.ledger.PersonBalance
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** People: balances across every group and direct, and "Settle up with" everywhere (sample data in DefaultSplitwiseRepository). */
class PeopleViewModelTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    private suspend fun SplitwiseViewModel.loaded() = uiState.first { it.isLoaded && it.currentUser != null }

    private suspend fun SplitwiseViewModel.balancesOf(personId: String) = loaded().friends.single { it.member.id == personId }.balances

    @Test
    fun friendBalances_countEveryGroupAndDirect_perCurrency() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())

        // David: owes you $10 in Tokyo, you owe him PKR 4,500 in Lahore; nothing direct. Was "settled" before.
        assertEquals(
            listOf(
                PersonBalance(pkr(-450_000), listOf(ContextBalance("group_lahore", pkr(-450_000)))),
                PersonBalance(usd(1_000), listOf(ContextBalance("group_tokyo", usd(1_000)))),
            ),
            viewModel.balancesOf("user_david"),
        )
        // Sarah: only the direct coffee. Tokyo simplifies her out of the user's debts (David pays her).
        assertEquals(listOf(PersonBalance(usd(700), listOf(ContextBalance(null, usd(700))))), viewModel.balancesOf("user_sarah"))
        assertEquals(usd(-2_200), viewModel.balancesOf("user_michael").single().net)
    }

    @Test
    fun removeFriend_blockedWhileADirectBalanceIsOpen_thenGoneFromFriends() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        viewModel.loaded()

        // Sarah: the direct coffee is still open.
        assertTrue(viewModel.removeFriend("user_sarah").exceptionOrNull()!!.message!!.contains("Settle up with Sarah"))
        // David: his balances are all in groups, so he can go; he stays a co-member, so his name still resolves.
        viewModel.removeFriend("user_david").getOrThrow()
        val state = viewModel.uiState.first { s -> s.friends.none { it.member.id == "user_david" } }
        assertTrue(state.members.any { it.id == "user_david" })
        assertTrue(state.friends.any { it.member.id == "user_sarah" })
        assertTrue("user_david" !in state.currentUser!!.friendIds)
    }

    @Test
    fun settleableDebts_listOnlyTheUsersOwn() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        viewModel.loaded()
        val mine = { debts: List<com.example.splitwise.data.model.Debt> -> debts.all { "user_me" in setOf(it.fromMemberId, it.toMemberId) } }

        // Tokyo simplifies to David paying Sarah too: that one isn't the user's to settle, in the group or with Sarah.
        assertTrue(viewModel.getGroupDebts("group_tokyo").any { it.fromMemberId == "user_david" && it.toMemberId == "user_sarah" })
        assertEquals(listOf("user_david" to "user_me"), viewModel.settleableDebts("group_tokyo", null).map { it.fromMemberId to it.toMemberId })
        assertTrue(mine(viewModel.settleableDebts(null, "user_sarah")))
        assertTrue(mine(viewModel.settleableDebts(null, null)))
    }

    @Test
    fun settleAllWith_onePaymentPerContext_leavesEveryContextAtZero() = runTest {
        val repository = DefaultSplitwiseRepository()
        val viewModel = SplitwiseViewModel(repository)
        viewModel.loaded()

        val result = viewModel.settleAllWith("user_david", timestamp = 1_000L, note = "Cash")

        assertTrue(result.failed.isEmpty())
        assertEquals(
            setOf(
                Triple("group_tokyo", "user_david" to "user_me", usd(1_000)),
                Triple("group_lahore", "user_me" to "user_david", pkr(450_000)),
            ),
            repository.settlements.value.map { Triple(it.groupId, it.fromMemberId to it.toMemberId, it.amount) }.toSet(),
        )
        assertEquals(result.saved.toSet(), repository.settlements.value.toSet())
        assertTrue(repository.settlements.value.all { it.timestamp == 1_000L && it.note == "Cash" && it.createdBy == "user_me" })
        assertTrue(viewModel.outstanding("user_david", "user_me", Currencies.USD, "group_tokyo").isZero)
        assertTrue(viewModel.outstanding("user_me", "user_david", Currencies.PKR, "group_lahore").isZero)
        viewModel.uiState.first { s -> s.friends.single { it.member.id == "user_david" }.balances.isEmpty() }
    }

    @Test
    fun settleAllWith_partialFailure_saysWhich_andTheRetryRecordsOnlyTheRest() = runTest {
        val repository = DefaultSplitwiseRepository()
        var lahoreFails = true
        val flaky = object : SplitwiseRepository by repository {
            override suspend fun addSettlement(settlement: Settlement): Result<Settlement> =
                if (settlement.groupId == "group_lahore" && lahoreFails) Result.failure(IllegalStateException("No connection"))
                else repository.addSettlement(settlement)
        }
        val viewModel = SplitwiseViewModel(flaky)
        viewModel.loaded()

        val first = viewModel.settleAllWith("user_david", timestamp = 1_000L, note = "")
        assertEquals(listOf("group_tokyo"), first.saved.map { it.groupId })
        assertEquals(listOf("group_lahore" to "No connection"), first.failed.map { (payment, error) -> payment.groupId to error.message })
        assertEquals(1, repository.settlements.value.size)

        // Once the state has the Tokyo payment, a retry plans (and records) only Lahore: Tokyo isn't paid twice.
        viewModel.uiState.first { s -> s.overallDebts.none { it.groupId == "group_tokyo" && it.fromMemberId == "user_david" } }
        lahoreFails = false
        val retry = viewModel.settleAllWith("user_david", timestamp = 1_000L, note = "")
        assertEquals(listOf("group_lahore"), retry.saved.map { it.groupId })
        assertTrue(retry.failed.isEmpty())
        assertEquals(2, repository.settlements.value.size)
    }
}
