package com.example.splitwise

import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.domain.ledger.LedgerCalculator
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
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

    private val ledger = LedgerCalculator()
    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    private fun DefaultSplitwiseRepository.balances() = ledger.balances(expenses.value, settlements.value)

    private fun coffee(id: String = newId(), paidBy: String = "user_me", groupId: String? = null) = Expense(
        id = id,
        groupId = groupId,
        title = "Coffee",
        total = usd(1_000),
        paidById = paidBy,
        splits = listOf(Split("user_me", usd(500)), Split("user_sarah", usd(500))),
        category = ExpenseCategory.FOOD_AND_DRINKS
    )

    @Test
    fun sampleData_hasSeveralCurrencies_eachZeroSum() {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.groups.value.any { it.currency == Currencies.PKR })
        assertTrue(repo.groups.value.any { it.currency == Currencies.USD })
        val balances = repo.balances()
        assertEquals(setOf(Currencies.PKR, Currencies.USD), balances.keys)
        balances.values.forEach { assertEquals(0L, it.values.sumOf { m -> m.minorUnits }) }
        // Every sample group expense is in its group's currency.
        repo.expenses.value.filter { it.groupId != null }.forEach { e ->
            assertEquals(e.title, repo.getGroup(e.groupId!!)!!.currency, e.total.currency)
        }
    }

    @Test
    fun repository_simplifiedDebts_arePositive() {
        val repo = DefaultSplitwiseRepository()
        val debts = ledger.simplifiedDebts(repo.expenses.value, repo.settlements.value)
        assertTrue("Debts should be generated", debts.isNotEmpty())
        assertTrue(debts.all { it.amount.isPositive })
    }

    @Test
    fun repository_addExpense_updatesBalances_andStampsCreator() = runTest {
        val repo = DefaultSplitwiseRepository()
        val before = repo.balances().getValue(Currencies.USD).getValue("user_me")

        val saved = repo.addExpense(coffee()).getOrThrow()
        assertEquals("user_me", saved.createdBy)

        // Paid $10.00, own share $5.00 → net +$5.00.
        assertEquals(before + usd(500), repo.balances().getValue(Currencies.USD).getValue("user_me"))
    }

    @Test
    fun repository_addExpense_keepsUserSelectedDate() = runTest {
        val repo = DefaultSplitwiseRepository()
        val lastWeek = System.currentTimeMillis() - 7 * 86_400_000L
        assertEquals(lastWeek, repo.addExpense(coffee().copy(timestamp = lastWeek)).getOrThrow().timestamp)
    }

    @Test
    fun repository_directFriendExpense_calculatesFriendBalance() = runTest {
        val repo = DefaultSplitwiseRepository()
        fun sarahBalance() = ledger.directBalance("user_me", "user_sarah", repo.expenses.value, repo.settlements.value)
        assertEquals(listOf(usd(700)), sarahBalance())

        repo.addExpense(coffee()).getOrThrow()
        assertEquals(listOf(usd(1_200)), sarahBalance())

        // A PKR direct expense shows up as its own currency, not added to the USD balance.
        repo.addExpense(
            Expense(newId(), null, "Chai", pkr(20_000), "user_me", listOf(Split("user_sarah", pkr(20_000))))
        ).getOrThrow()
        assertEquals(listOf(pkr(20_000), usd(1_200)), sarahBalance())
    }

    @Test
    fun repository_addExpense_sameIdTwice_storesOneRecordAndSucceedsBothTimes() = runTest {
        val repo = DefaultSplitwiseRepository()
        val draft = coffee()
        val count = repo.expenses.value.size

        val first = repo.addExpense(draft)
        val retry = repo.addExpense(draft)

        assertTrue(first.isSuccess && retry.isSuccess)
        assertEquals(first.getOrThrow(), retry.getOrThrow())
        assertEquals(count + 1, repo.expenses.value.size)
    }

    @Test
    fun repository_addGroupAndSettlement_sameIdTwice_areIdempotent() = runTest {
        val repo = DefaultSplitwiseRepository()
        val group = Group(id = newId(), name = "Trip", currency = Currencies.EUR, memberIds = listOf("user_sarah"))
        repo.addGroup(group).getOrThrow()
        val stored = repo.addGroup(group).getOrThrow()
        assertEquals(1, repo.groups.value.count { it.id == group.id })
        assertEquals(listOf("user_sarah", "user_me"), stored.memberIds)
        assertEquals("user_me", stored.createdBy)

        val settlement = Settlement(newId(), group.id, "user_sarah", "user_me", Money(2_550, Currencies.EUR))
        repo.addSettlement(settlement).getOrThrow()
        assertTrue(repo.addSettlement(settlement).isSuccess)
        assertEquals(1, repo.settlements.value.count { it.id == settlement.id })
    }

    @Test
    fun repository_addExpense_validatesBeforeWriting() = runTest {
        val repo = DefaultSplitwiseRepository()
        val count = repo.expenses.value.size
        suspend fun failure(e: Expense) = repo.addExpense(e).exceptionOrNull()?.message.orEmpty()

        assertTrue(failure(coffee().copy(total = usd(900))).contains("Splits add up to"))
        assertTrue(failure(coffee().copy(splits = listOf(Split("user_me", usd(500)), Split("user_sarah", pkr(500))))).contains("USD"))
        assertTrue(failure(coffee().copy(title = "  ")).contains("title"))
        assertTrue(failure(coffee().copy(title = "x".repeat(101))).contains("100"))
        assertTrue(failure(coffee().copy(notes = "x".repeat(1_001))).contains("1000"))
        assertTrue(failure(coffee().copy(splits = listOf(Split("user_me", usd(500)), Split("user_me", usd(500))))).contains("once"))
        assertTrue(failure(coffee().copy(splits = emptyList())).contains("at least one"))
        val tooMany = (1..101).map { Split("m$it", usd(10)) }
        assertTrue(failure(coffee().copy(total = usd(1_010), splits = tooMany)).contains("at most 100"))
        // The creator must be the payer or in the split.
        val unrelated = coffee(paidBy = "user_david").copy(splits = listOf(Split("user_sarah", usd(500)), Split("user_david", usd(500))))
        assertTrue(failure(unrelated).contains("you paid for or are part of"))

        assertEquals("Nothing was written", count, repo.expenses.value.size)
    }

    @Test
    fun repository_addSettlement_rejectsNonParticipantCreatorAndSelfPayment() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.addSettlement(Settlement(newId(), null, "user_sarah", "user_david", usd(100))).isFailure)
        assertTrue(repo.addSettlement(Settlement(newId(), null, "user_me", "user_me", usd(100))).isFailure)
        assertTrue(repo.addSettlement(Settlement(newId(), null, "user_me", "user_sarah", usd(0))).isFailure)
        assertTrue(repo.settlements.value.isEmpty())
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
