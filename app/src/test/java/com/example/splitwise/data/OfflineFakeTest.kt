package com.example.splitwise.data

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.sync.OfflineException
import com.example.splitwise.data.sync.OnlineOnly
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M8 behaviour of the fake repository that the UI tests drive: offline queueing, online-only gating, rejections. */
class OfflineFakeTest {

    private val repo = DefaultSplitwiseRepository().apply { setOnlineForTest(false) }
    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    private val coffee = Expense(
        id = newId(), groupId = null, title = "Coffee", total = usd(1_000), paidById = "user_me",
        splits = listOf(Split("user_me", usd(500)), Split("user_sarah", usd(500))),
    )

    @Test
    fun offline_servesCache_andQueuesCreatesAsPending() = runTest {
        assertEquals(true, (repo.syncState.value as SyncState.Synced).fromCache)
        assertFalse(repo.isOnline.value)

        assertTrue(repo.addExpense(coffee).isSuccess)
        assertTrue(repo.expenses.value.any { it.id == coffee.id })
        assertEquals(setOf(coffee.id), repo.pendingIds.value)

        repo.setOnlineForTest(true)
        assertTrue(repo.pendingIds.value.isEmpty())
        assertEquals(false, (repo.syncState.value as SyncState.Synced).fromCache)
    }

    @Test
    fun onlineOnlyOperations_failAtOnceWithAReadableMessage() = runTest {
        val expenseId = repo.expenses.value.first { it.createdBy == "user_me" }.id

        listOf(
            repo.deleteExpense(expenseId) to OnlineOnly.EDIT,
            repo.restoreExpense(expenseId) to OnlineOnly.EDIT,
            repo.leaveGroup("group_tokyo") to OnlineOnly.GROUP,
            repo.addGuest("group_tokyo", "Kim") to OnlineOnly.GROUP,
            repo.acceptInvitation("any") to OnlineOnly.INVITATION,
        ).forEach { (result, message) ->
            val error = result.exceptionOrNull()
            assertTrue("$error", error is OfflineException)
            assertEquals(message, error!!.message)
        }
        // Nothing changed.
        assertTrue(repo.expenses.value.any { it.id == expenseId })

        repo.setOnlineForTest(true)
        assertTrue(repo.deleteExpense(expenseId).isSuccess)
    }

    @Test
    fun rejection_removesTheRecord_keepsARepairableDraft_andARetryClearsIt() = runTest {
        repo.addExpense(coffee)
        repo.rejectPendingForTest(coffee.id)

        assertFalse(repo.expenses.value.any { it.id == coffee.id })
        assertTrue(repo.pendingIds.value.isEmpty())
        val rejected = repo.rejectedWrites.value.single()
        val draft = rejected.expense!!.toExpense(rejected.id)!!
        assertEquals(coffee.copy(createdBy = ""), draft.copy(createdBy = ""))

        // Edit and retry: same id, fixed title.
        repo.setOnlineForTest(true)
        assertTrue(repo.addExpense(draft.copy(title = "Coffee beans")).isSuccess)
        assertTrue(repo.rejectedWrites.value.isEmpty())
    }

    @Test
    fun discard_dropsTheRepairRecord() = runTest {
        repo.addExpense(coffee)
        repo.rejectPendingForTest(coffee.id)
        repo.discardRejectedWrite(coffee.id)
        assertTrue(repo.rejectedWrites.value.isEmpty())
    }
}
