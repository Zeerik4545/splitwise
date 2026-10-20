package com.example.splitwise

import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun repository_addExpense_updatesBalances() = runTest {
        val repo = DefaultSplitwiseRepository()
        val currentUserId = repo.currentUser.value!!.id
        val initialBal = repo.calculateBalances(null)[currentUserId] ?: 0.0

        val sarah = repo.members.value.first { it.id == "user_sarah" }
        val result = repo.addExpense(
            title = "Coffee",
            amount = 10.0,
            paidById = currentUserId,
            splits = listOf(
                Split(currentUserId, 5.0),
                Split(sarah.id, 5.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS
        )
        assertTrue(result.isSuccess)

        val updatedBal = repo.calculateBalances(null)[currentUserId] ?: 0.0
        // Current user paid $10 and their share was $5, so their net balance should increase by $5
        assertEquals(initialBal + 5.0, updatedBal, 0.05)
    }

    @Test
    fun repository_directFriendExpense_calculatesFriendBalance() = runTest {
        val repo = DefaultSplitwiseRepository()
        val currentUserId = repo.currentUser.value!!.id
        val sarah = repo.members.value.first { it.id == "user_sarah" }

        val initialFriendBal = repo.getFriendDirectBalance(sarah.id)

        // User pays $30 for lunch with Sarah 50/50
        val result = repo.addExpense(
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
        assertTrue(result.isSuccess)

        val updatedFriendBal = repo.getFriendDirectBalance(sarah.id)
        // Sarah owes $15 more
        assertEquals(initialFriendBal + 15.0, updatedFriendBal, 0.05)
    }

    @Test
    fun repository_signUpAndAuthFlow() = runTest {
        val repo = DefaultSplitwiseRepository()
        val authResult = repo.signUp(name = "Jordan Lee", email = "jordan@example.com", password = "securepassword123")
        assertTrue(authResult is AuthResult.Success)
        val newUser = (authResult as AuthResult.Success).member
        assertEquals(newUser.id, repo.currentUser.value?.id)
        assertEquals("Jordan Lee", repo.currentUser.value?.name)

        repo.signOut()
        assertNull(repo.currentUser.value)

        val signInResult = repo.signIn("jordan@example.com", "securepassword123")
        assertTrue(signInResult is AuthResult.Success)
        assertEquals(newUser.id, repo.currentUser.value?.id)
    }

    @Test
    fun repository_signUpDuplicateEmail_returnsError() = runTest {
        val repo = DefaultSplitwiseRepository()
        val firstResult = repo.signUp(name = "User One", email = "unique@example.com", password = "password123")
        assertTrue(firstResult is AuthResult.Success)

        val duplicateResult = repo.signUp(name = "Impersonator", email = "unique@example.com", password = "password123")
        assertTrue("Duplicate signup must be rejected", duplicateResult is AuthResult.Error)
    }

    @Test
    fun repository_signUpWeakPassword_returnsError() = runTest {
        val repo = DefaultSplitwiseRepository()
        val result = repo.signUp(name = "Short Pass", email = "short@example.com", password = "123")
        assertTrue("Password under 6 chars must be rejected", result is AuthResult.Error)
    }

    @Test
    fun repository_addFriendByEmail_existingUser_addsToFriends() = runTest {
        val repo = DefaultSplitwiseRepository()
        val userMe = repo.currentUser.value!!

        // Sign in as a brand-new user with no friends
        val authResult = repo.signUp(name = "Zack", email = "zack@example.com", password = "password123")
        assertTrue(authResult is AuthResult.Success)
        val newUser = (authResult as AuthResult.Success).member
        assertTrue(newUser.friendIds.isEmpty())

        // Add Alex (alex@example.com) by email
        val result = repo.addFriendByEmail("alex@example.com")
        assertTrue(result is com.example.splitwise.data.AddFriendResult.Success)
        val successResult = result as com.example.splitwise.data.AddFriendResult.Success
        assertEquals("user_me", successResult.friend.id)
        assertTrue(repo.currentUser.value!!.friendIds.contains("user_me"))
    }

    @Test
    fun repository_addFriendByEmail_self_returnsCannotAddSelf() = runTest {
        val repo = DefaultSplitwiseRepository()
        val result = repo.addFriendByEmail(repo.currentUser.value!!.email)
        assertTrue(result is com.example.splitwise.data.AddFriendResult.CannotAddSelf)
    }

    @Test
    fun repository_addFriendByEmail_alreadyFriends_returnsAlreadyFriends() = runTest {
        val repo = DefaultSplitwiseRepository()
        val result = repo.addFriendByEmail("sarah.chen@example.com")
        assertTrue(result is com.example.splitwise.data.AddFriendResult.AlreadyFriends)
    }

    @Test
    fun repository_addExpense_mismatchedSplits_returnsFailure() = runTest {
        val repo = DefaultSplitwiseRepository()
        val currentUserId = repo.currentUser.value!!.id
        val result = repo.addExpense(
            title = "Invalid Split Expense",
            amount = 100.0,
            paidById = currentUserId,
            splits = listOf(
                Split(currentUserId, 40.0),
                Split("user_sarah", 50.0) // 40 + 50 = 90 != 100
            ),
            category = ExpenseCategory.OTHER
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("does not match total") == true)
    }

    @Test
    fun repository_deleteExpense_success() = runTest {
        val repo = DefaultSplitwiseRepository()
        val existingExpense = repo.expenses.value.first()
        val successResult = repo.deleteExpense(existingExpense.id)
        assertTrue(successResult.isSuccess)
        assertTrue(repo.expenses.value.none { it.id == existingExpense.id })

        // Deleting non-existent expense is idempotent and succeeds without throwing
        val secondResult = repo.deleteExpense("non_existent_id")
        assertTrue(secondResult.isSuccess)
    }

    @Test
    fun repository_addGroup_and_addSettlement_success() = runTest {
        val repo = DefaultSplitwiseRepository()
        val currentUserId = repo.currentUser.value!!.id

        val groupResult = repo.addGroup(
            name = "Weekend Getaway",
            category = com.example.splitwise.data.model.GroupCategory.TRIP,
            memberIds = listOf(currentUserId, "user_sarah")
        )
        assertTrue(groupResult.isSuccess)
        val group = groupResult.getOrThrow()
        assertTrue(repo.groups.value.any { it.id == group.id })

        val settlementResult = repo.addSettlement(
            fromMemberId = "user_sarah",
            toMemberId = currentUserId,
            amount = 25.50,
            groupId = group.id
        )
        assertTrue(settlementResult.isSuccess)
        val settlement = settlementResult.getOrThrow()
        assertTrue(repo.settlements.value.any { it.id == settlement.id })
    }

    private fun DefaultSplitwiseRepository.signedIn(): SessionState.SignedIn {
        val state = sessionState.value
        assertTrue("Expected SignedIn but was $state", state is SessionState.SignedIn)
        state as SessionState.SignedIn
        assertEquals("currentUser must match the session member", state.member, currentUser.value)
        return state
    }

    @Test
    fun session_initialState_isSignedInAndVerified() {
        val repo = DefaultSplitwiseRepository()
        val state = repo.signedIn()
        assertEquals("user_me", state.member.id)
        assertTrue(state.isEmailVerified)
    }

    @Test
    fun session_signUpSignOutSignIn_transitions() = runTest {
        val repo = DefaultSplitwiseRepository()

        repo.signUp(name = "Jordan Lee", email = "jordan@example.com", password = "password123")
        val afterSignUp = repo.signedIn()
        assertEquals("jordan@example.com", afterSignUp.member.email)
        assertFalse("New email accounts start unverified", afterSignUp.isEmailVerified)

        repo.signOut()
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
        assertNull(repo.currentUser.value)

        repo.signIn("jordan@example.com", "password123")
        assertTrue(repo.signedIn().isEmailVerified)
    }

    @Test
    fun session_failedSignIn_staysSignedOut() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signOut()
        val result = repo.signIn("nobody@example.com", "password123")
        assertTrue(result is AuthResult.Error)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
    }

    @Test
    fun session_friendChanges_keepSessionMemberInSync() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.addFriendByEmail("newfriend@example.com", "New Friend")
        val state = repo.signedIn()
        assertEquals(5, state.member.friendIds.size)
        assertTrue(state.isEmailVerified)
    }

    @Test
    fun google_existingEmail_signsInAsExistingMember() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signOut()
        val membersBefore = repo.members.value.size

        val result = repo.signInWithGoogle("Sarah.Chen@example.com")
        assertTrue(result is AuthResult.Success)
        val state = repo.signedIn()
        assertEquals("user_sarah", state.member.id)
        assertTrue(state.isEmailVerified)
        assertEquals("No duplicate profile", membersBefore, repo.members.value.size)
    }

    @Test
    fun google_newEmail_createsMemberAndSignsIn() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signOut()

        val result = repo.signInWithGoogle("riley@gmail.com")
        assertTrue(result is AuthResult.Success)
        val state = repo.signedIn()
        assertEquals("Riley", state.member.name)
        assertEquals("riley@gmail.com", state.member.email)
        assertTrue(state.isEmailVerified)
        assertTrue(repo.members.value.any { it.id == state.member.id })
    }

    @Test
    fun google_blankOrInvalidToken_returnsErrorAndStaysSignedOut() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signOut()
        assertTrue(repo.signInWithGoogle("") is AuthResult.Error)
        assertTrue(repo.signInWithGoogle("not-an-email") is AuthResult.Error)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
    }

    @Test
    fun passwordReset_neverRevealsWhetherAccountExists() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.sendPasswordReset("alex@example.com").isSuccess)
        assertTrue(repo.sendPasswordReset("  Nobody@Example.com ").isSuccess)
        assertTrue(repo.sendPasswordReset("not-an-email").isFailure)
        assertTrue(repo.sendPasswordReset("").isFailure)
    }

    @Test
    fun verification_resendAndRefresh() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signUp(name = "Casey", email = "casey@example.com", password = "password123")
        assertFalse(repo.signedIn().isEmailVerified)

        assertTrue(repo.resendVerificationEmail().isSuccess)
        assertEquals(true, repo.refreshEmailVerification().getOrNull())
        assertTrue(repo.signedIn().isEmailVerified)

        repo.signOut()
        assertTrue(repo.resendVerificationEmail().isFailure)
        assertTrue(repo.refreshEmailVerification().isFailure)
        assertEquals(SessionState.SignedOut, repo.sessionState.value)
    }

    @Test
    fun syncState_isSyncedAndRetryRestoresIt() {
        val repo = DefaultSplitwiseRepository()
        val initial = repo.syncState.value
        assertTrue("Expected Synced but was $initial", initial is SyncState.Synced)
        initial as SyncState.Synced
        assertFalse(initial.fromCache)
        assertNotNull(initial.lastSyncedAt)

        repo.setSyncStateForTest(SyncState.Failed("Couldn't load", permissionDenied = false))
        assertTrue(repo.syncState.value is SyncState.Failed)

        repo.retrySync()
        assertEquals(initial, repo.syncState.value)
    }
}
