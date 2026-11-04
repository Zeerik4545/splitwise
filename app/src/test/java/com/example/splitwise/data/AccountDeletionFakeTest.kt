package com.example.splitwise.data

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Account deletion (docs/PLAN.md M9): the balance gate, and the fake repository the UI tests drive. */
class AccountDeletionFakeTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    @Test
    fun blockers_areEveryOpenDebtOfTheUser_perGroupAndDirect() {
        // In g1 Bea owes me 5.00; directly I owe Cal 3.00. Dan and Eve's debt in g1 isn't mine.
        val inGroup = Expense(
            id = "e1", groupId = "g1", title = "Taxi", total = usd(1_000), paidById = "me",
            splits = listOf(Split("me", usd(500)), Split("bea", usd(500))),
        )
        val notMine = Expense(
            id = "e2", groupId = "g1", title = "Snacks", total = usd(400), paidById = "dan",
            splits = listOf(Split("dan", usd(200)), Split("eve", usd(200))),
        )
        val direct = Expense(
            id = "e3", groupId = null, title = "Lunch", total = usd(600), paidById = "cal",
            splits = listOf(Split("me", usd(300)), Split("cal", usd(300))),
        )
        val expenses = listOf(inGroup, notMine, direct)
        assertEquals(
            setOf(Debt("me", "cal", usd(300)), Debt("bea", "me", usd(500), "g1")),
            accountDeletionBlockers("me", expenses, emptyList()).toSet(),
        )

        val settled = listOf(
            Settlement(id = "s1", groupId = null, fromMemberId = "me", toMemberId = "cal", amount = usd(300)),
            Settlement(id = "s2", groupId = "g1", fromMemberId = "bea", toMemberId = "me", amount = usd(500)),
        )
        assertTrue(accountDeletionBlockers("me", expenses, settled).isEmpty())
        // Soft-deleted expenses never count.
        assertTrue(accountDeletionBlockers("me", expenses.map { it.copy(deleted = true) }, emptyList()).isEmpty())
    }

    @Test
    fun gate_needsTheServerConfirmedLedger_beforeBalancesCount() {
        // An open balance the cache hasn't loaded yet: only a server-confirmed, fully synced ledger may say "settled".
        val synced = SyncState.Synced(fromCache = false, lastSyncedAt = 1L)
        fun gate(online: Boolean = true, sync: SyncState = synced, pending: Set<String> = emptySet()) =
            accountDeletionGate("me", online, sync, pending, emptyList(), emptyList())
        assertEquals(AccountDeletionResult.Failed(PasswordChangeError.OFFLINE, dataRemoved = false), gate(online = false))
        assertEquals(AccountDeletionResult.NotSynced, gate(sync = SyncState.Loading))
        assertEquals(AccountDeletionResult.NotSynced, gate(sync = SyncState.Synced(fromCache = true, lastSyncedAt = 1L)))
        assertEquals(AccountDeletionResult.NotSynced, gate(sync = SyncState.Failed("x", permissionDenied = false)))
        assertEquals(AccountDeletionResult.NotSynced, gate(pending = setOf("s1")))
        assertNull(gate())
    }

    @Test
    fun unsyncedLedger_blocksDeletion_andNothingChanges() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signIn("sara.malik@test.dev", "anything")
        repo.setSyncStateForTest(SyncState.Loading)
        assertEquals(AccountDeletionResult.NotSynced, repo.deleteAccount(Reauthentication.Password(DefaultSplitwiseRepository.INITIAL_PASSWORD)))
        assertEquals("user_sara", repo.currentUser.value?.id)
    }

    @Test
    fun openBalances_blockDeletion_andNothingChanges() = runTest {
        val repo = DefaultSplitwiseRepository() // Alex: sample data with open balances
        val result = repo.deleteAccount(Reauthentication.Password(DefaultSplitwiseRepository.INITIAL_PASSWORD))
        assertTrue(result is AccountDeletionResult.Blocked && result.openBalances.isNotEmpty())
        assertEquals("Alex", repo.currentUser.value?.name)
    }

    @Test
    fun settledUser_deletes_afterReauth_leavingATombstone() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signIn("sara.malik@test.dev", "anything")
        val sara = repo.currentUser.value!!
        repo.addFriendByEmail("alex@example.com")
        assertTrue(sara.id in repo.getMember("user_me")!!.friendIds)

        assertEquals(AccountDeletionResult.NeedsReauth, repo.deleteAccount(Reauthentication.Password("wrong")))
        repo.setOnlineForTest(false)
        assertEquals(
            AccountDeletionResult.Failed(PasswordChangeError.OFFLINE, dataRemoved = false),
            repo.deleteAccount(Reauthentication.Password(DefaultSplitwiseRepository.INITIAL_PASSWORD)),
        )
        repo.setOnlineForTest(true)
        assertEquals(sara.id, repo.currentUser.value?.id)

        assertEquals(AccountDeletionResult.Done, repo.deleteAccount(Reauthentication.Password(DefaultSplitwiseRepository.INITIAL_PASSWORD)))
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        val stone = repo.getMember(sara.id)!!
        assertEquals(DELETED_USER_NAME, stone.name)
        assertEquals("", stone.email)
        assertTrue(stone.deleted)
        assertTrue(stone.friendIds.isEmpty())
        assertFalse(sara.id in repo.getMember("user_me")!!.friendIds)
        assertNull(repo.findUserByPhone("+923001234567").getOrThrow())
    }

    @Test
    fun deletion_leavesEveryGroup_andHandsOwnedOnesToTheNextMember() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.createGroup(Group(id = "g_alex", name = "Alex's", memberIds = listOf("user_me", "user_sara")), emptyList()).getOrThrow()
        repo.signIn("sara.malik@test.dev", "anything")
        repo.createGroup(Group(id = "g_sara", name = "Sara's", memberIds = listOf("user_sara", "user_emma", "user_me")), emptyList()).getOrThrow()
        repo.createGroup(Group(id = "g_solo", name = "Solo", memberIds = listOf("user_sara"), guests = listOf(Guest("guest_sam", "Sam"))), emptyList()).getOrThrow()

        assertEquals(AccountDeletionResult.Done, repo.deleteAccount(Reauthentication.Password(DefaultSplitwiseRepository.INITIAL_PASSWORD)))
        assertEquals(listOf("user_me"), repo.getGroup("g_alex")!!.memberIds)
        val handedOver = repo.getGroup("g_sara")!!
        assertEquals(listOf("user_emma", "user_me"), handedOver.memberIds)
        assertEquals("user_emma", handedOver.createdBy)
        // Nobody else is in it, so it stays as it was.
        assertEquals(listOf("user_sara"), repo.getGroup("g_solo")!!.memberIds)
    }

    @Test
    fun googleAccount_reauthsWithTheSameGoogleAccount() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signInWithGoogle("sara.malik@test.dev")
        assertEquals(AccountDeletionResult.NeedsReauth, repo.deleteAccount(Reauthentication.Google("someone.else@test.dev")))
        assertEquals(AccountDeletionResult.Done, repo.deleteAccount(Reauthentication.Google("sara.malik@test.dev")))
        assertNull(repo.currentUser.value)
    }
}
