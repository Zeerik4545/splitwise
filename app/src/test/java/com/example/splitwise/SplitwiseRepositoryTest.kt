package com.example.splitwise

import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.AddFriendResult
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

        // M6: a payment needs a debt to settle (overpayment is blocked).
        repo.addExpense(Expense(newId(), group.id, "Hotel", Money(5_100, Currencies.EUR), "user_me",
            listOf(Split("user_me", Money(2_550, Currencies.EUR)), Split("user_sarah", Money(2_550, Currencies.EUR))))).getOrThrow()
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
        repo.signIn("michael.b@example.com", "password123")
        assertTrue(repo.addFriendByEmail("sarah.chen@example.com") is AddFriendResult.Success)
        val state = repo.signedIn()
        assertEquals(listOf("user_me", "user_sarah"), state.member.friendIds)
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

    // ---- M4: groups, guests, invitations ----

    private fun DefaultSplitwiseRepository.group(id: String) = getGroup(id)!!
    private fun DefaultSplitwiseRepository.invitation(id: String) = invitations.value.first { it.id == id }
    private fun Result<*>.message() = exceptionOrNull()?.message.orEmpty()
    private val skiInvite = Invitation.groupInviteId("group_ski", "alex@example.com")

    @Test
    fun m4_sampleData_hasGuest_andInvitationsBothWays() {
        val repo = DefaultSplitwiseRepository()
        assertEquals(listOf(Guest("guest_kenji", "Kenji")), repo.group("group_tokyo").guests)
        val invitations = repo.invitations.value
        assertTrue(invitations.any { it.email == "alex@example.com" && it.status == InvitationStatus.PENDING })
        assertTrue(invitations.count { it.invitedBy == "user_me" } >= 2)
        assertEquals("group_ski__alex@example.com", skiInvite)
    }

    @Test
    @Suppress("DEPRECATION")
    fun m4_addMember_isUnsupported() = runTest {
        val repo = DefaultSplitwiseRepository()
        val count = repo.members.value.size
        assertTrue(repo.addMember("Maya").exceptionOrNull() is UnsupportedOperationException)
        assertEquals(count, repo.members.value.size)
    }

    @Test
    fun m4_addFriendByEmail_unknownEmail_invites_neverCreatesUser() = runTest {
        val repo = DefaultSplitwiseRepository()
        val count = repo.members.value.size

        val result = repo.addFriendByEmail("  New.Friend@Example.com ")
        assertTrue(result is AddFriendResult.Invited)
        val invitation = (result as AddFriendResult.Invited).invitation
        assertEquals("friend__user_me__new.friend@example.com", invitation.id)
        assertEquals("new.friend@example.com", invitation.email)
        assertNull(invitation.groupId)
        assertEquals(InvitationStatus.PENDING, invitation.status)
        assertEquals(count, repo.members.value.size)

        // Same email again: the existing pending invitation, not a second one.
        assertEquals(invitation, (repo.addFriendByEmail("new.friend@example.com") as AddFriendResult.Invited).invitation)
        assertEquals(1, repo.invitations.value.count { it.id == invitation.id })
        assertTrue(repo.addFriendByEmail("not-an-email") is AddFriendResult.InvalidEmail)
    }

    @Test
    fun m4_friendInvitation_acceptedBySignUp_linksBothUsers() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.signUp("Priya", "priya@example.com", "password123")
        val priyaId = repo.currentUser.value!!.id
        val incoming = repo.invitations.value.single()
        assertEquals(Invitation.friendInviteId("user_me", "priya@example.com"), incoming.id)

        repo.acceptInvitation(incoming.id).getOrThrow()

        assertEquals(listOf("user_me"), repo.currentUser.value!!.friendIds)
        assertTrue(priyaId in repo.getMember("user_me")!!.friendIds)
        assertTrue(repo.invitations.value.isEmpty())
        assertTrue(repo.acceptInvitation(incoming.id).isFailure)
    }

    @Test
    fun m4_createGroup_withGuestAndInvites_isAtomicAndIdempotent() = runTest {
        val repo = DefaultSplitwiseRepository()
        val guest = Guest(Guest.ID_PREFIX + "1", " Sam ")
        val draft = Group(id = "g_new", name = " Beach ", memberIds = listOf("user_sarah"), guests = listOf(guest))

        val created = repo.createGroup(draft, listOf("Zoe@Example.com", "zoe@example.com ", "max@example.com")).getOrThrow()

        assertEquals("Beach", created.name)
        assertEquals(listOf("user_sarah", "user_me"), created.memberIds)
        assertEquals("user_me", created.createdBy)
        assertEquals(listOf(Guest(guest.id, "Sam")), created.guests)
        val sent = repo.invitations.value.filter { it.groupId == "g_new" }
        assertEquals(listOf("g_new__zoe@example.com", "g_new__max@example.com"), sent.map { it.id })
        assertTrue(sent.all { it.groupName == "Beach" && it.invitedBy == "user_me" && it.inviterName == "Alex" })

        // Retry with the same id: one group, no duplicate invitations.
        assertEquals(created, repo.createGroup(draft, listOf("zoe@example.com")).getOrThrow())
        assertEquals(1, repo.groups.value.count { it.id == "g_new" })
        assertEquals(2, repo.invitations.value.count { it.groupId == "g_new" })
    }

    @Test
    fun m4_createGroup_rejectsSelfInviteInvalidEmailAndEmptyGroup_writingNothing() = runTest {
        val repo = DefaultSplitwiseRepository()
        val groups = repo.groups.value.size
        val invitations = repo.invitations.value.size
        val solo = Group(id = newId(), name = "Solo", memberIds = emptyList())

        assertTrue(repo.createGroup(solo, listOf("alex@example.com")).message().contains("yourself"))
        assertTrue(repo.createGroup(solo, listOf("nope")).message().contains("valid email"))
        assertTrue(repo.createGroup(solo, emptyList()).message().contains("at least one"))
        assertTrue(repo.createGroup(solo.copy(guests = listOf(Guest("x", "Bad id"))), emptyList()).isFailure)

        assertEquals(groups, repo.groups.value.size)
        assertEquals(invitations, repo.invitations.value.size)
    }

    @Test
    fun m4_guests_canPayAndSplitGroupExpenses_outsidersCannot() = runTest {
        val repo = DefaultSplitwiseRepository()
        val guest = repo.addGuest("group_tokyo", "Yui").getOrThrow()
        assertTrue(Guest.isGuestId(guest.id))

        val taxi = Expense(
            newId(), "group_tokyo", "Taxi", usd(1_000), guest.id,
            listOf(Split("user_me", usd(500)), Split(guest.id, usd(500)))
        )
        assertTrue(repo.addExpense(taxi).isSuccess)

        // Emma isn't in the Tokyo group.
        val outsider = taxi.copy(id = newId(), paidById = "user_me", splits = listOf(Split("user_me", usd(500)), Split("user_emma", usd(500))))
        assertTrue(repo.addExpense(outsider).message().contains("member or guest"))
        assertTrue(repo.addExpense(taxi.copy(id = newId(), groupId = "missing")).isFailure)
    }

    @Test
    fun m4_updateGroup_membersOnly() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.updateGroup("group_apt", " Flat 4B ", GroupCategory.OTHER).getOrThrow()
        assertEquals("Flat 4B", repo.group("group_apt").name)
        assertEquals(GroupCategory.OTHER, repo.group("group_apt").category)

        assertTrue(repo.updateGroup("group_ski", "Mine now", GroupCategory.OTHER).isFailure)
        assertTrue(repo.updateGroup("group_apt", "  ", GroupCategory.OTHER).isFailure)
    }

    @Test
    fun m4_removeFromGroup_ownerOnly_andBlockedWhileBalanceOpen() = runTest {
        val repo = DefaultSplitwiseRepository()
        // Alex owns Tokyo: Kenji has no balance, Sarah does.
        repo.removeFromGroup("group_tokyo", "guest_kenji").getOrThrow()
        assertTrue(repo.group("group_tokyo").guests.isEmpty())
        assertTrue(repo.removeFromGroup("group_tokyo", "user_sarah").message().contains("Settle all balances"))
        assertTrue(repo.removeFromGroup("group_tokyo", "user_me").message().contains("owner"))
        assertTrue("user_sarah" in repo.group("group_tokyo").memberIds)

        // David owns the apartment; Alex can't remove anyone there.
        assertTrue(repo.removeFromGroup("group_apt", "user_emma").message().contains("Only the owner"))
    }

    @Test
    fun m4_leaveGroup_ownerCantLeave_balanceBlocks_zeroBalanceLeaves() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.leaveGroup("group_tokyo").message().contains("owner"))
        assertTrue(repo.leaveGroup("group_apt").message().contains("Settle all balances"))
        assertTrue("user_me" in repo.group("group_apt").memberIds)

        repo.acceptInvitation(skiInvite).getOrThrow()
        repo.leaveGroup("group_ski").getOrThrow()
        assertEquals(listOf("user_david", "user_sarah"), repo.group("group_ski").memberIds)
    }

    @Test
    fun m4_invitationTransitions_acceptDeclineCancel() = runTest {
        val repo = DefaultSplitwiseRepository()

        repo.acceptInvitation(skiInvite).getOrThrow()
        assertTrue("user_me" in repo.group("group_ski").memberIds)
        assertTrue("Accepted invitations drop out of the invitee's list", repo.invitations.value.none { it.id == skiInvite })
        assertTrue(repo.declineInvitation(skiInvite).isFailure)

        // Outgoing: only the inviter may cancel, and only while pending.
        val miaInvite = Invitation.groupInviteId("group_tokyo", "mia@example.com")
        assertTrue(repo.acceptInvitation(miaInvite).message().contains("isn't addressed to you"))
        repo.signIn("david.kim@example.com", "password123")
        assertTrue(repo.cancelInvitation(miaInvite).message().contains("Only the person"))
        repo.signIn("alex@example.com", "password123")
        repo.cancelInvitation(miaInvite).getOrThrow()
        assertEquals(InvitationStatus.CANCELLED, repo.invitation(miaInvite).status)
        assertTrue(repo.cancelInvitation(miaInvite).isFailure)

        // Re-inviting reuses the same document and makes it pending again.
        assertEquals(miaInvite, repo.inviteToGroup("group_tokyo", "MIA@example.com").getOrThrow().id)
        assertEquals(InvitationStatus.PENDING, repo.invitation(miaInvite).status)
    }

    @Test
    fun m4_deleteInvitation_byInviterOnly_inAnyStatus() = runTest {
        val repo = DefaultSplitwiseRepository()
        val miaInvite = Invitation.groupInviteId("group_tokyo", "mia@example.com")
        val priyaInvite = repo.invitations.value.first { it.email == "priya@example.com" }.id

        repo.signIn("david.kim@example.com", "password123")
        assertTrue(repo.deleteInvitation(miaInvite).message().contains("Only the person"))
        repo.signIn("alex@example.com", "password123")

        // Pending: gone for both sides.
        repo.deleteInvitation(miaInvite).getOrThrow()
        assertTrue(repo.invitations.value.none { it.id == miaInvite })
        repo.deleteInvitation(miaInvite).getOrThrow() // already gone

        // Cancelled first, then deleted.
        repo.cancelInvitation(priyaInvite).getOrThrow()
        repo.deleteInvitation(priyaInvite).getOrThrow()
        assertTrue(repo.invitations.value.none { it.id == priyaInvite })

        // Inviting again starts a fresh one.
        assertEquals(InvitationStatus.PENDING, repo.inviteToGroup("group_tokyo", "mia@example.com").getOrThrow().status)
    }

    @Test
    fun m4_decline_leavesGroupUntouched() = runTest {
        val repo = DefaultSplitwiseRepository()
        repo.declineInvitation(skiInvite).getOrThrow()
        assertTrue("user_me" !in repo.group("group_ski").memberIds)
        assertTrue(repo.invitations.value.none { it.id == skiInvite })
        repo.signIn("david.kim@example.com", "password123")
        assertEquals(InvitationStatus.DECLINED, repo.invitation(skiInvite).status)
    }

    @Test
    fun m4_inviteToGroup_validatesAndDedupes() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.inviteToGroup("group_tokyo", "alex@example.com").message().contains("yourself"))
        assertTrue(repo.inviteToGroup("group_tokyo", "sarah.chen@example.com").message().contains("already in"))
        assertTrue(repo.inviteToGroup("group_ski", "zoe@example.com").message().contains("not a member"))

        val first = repo.inviteToGroup("group_tokyo", "emma.w@example.com").getOrThrow()
        assertEquals("group_tokyo__emma.w@example.com", first.id)
        assertEquals(first, repo.inviteToGroup("group_tokyo", "Emma.W@example.com").getOrThrow())
    }
}
