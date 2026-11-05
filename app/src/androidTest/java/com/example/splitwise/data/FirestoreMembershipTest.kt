package com.example.splitwise.data

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.auth
import dev.gitlive.firebase.firestore.firestore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * M4 membership through [FirestoreSplitwiseRepository] against the Auth (9099) and Firestore (8080)
 * emulators running the M4 rules: groups with guests and invitations, joining by invitation, group
 * ledger visibility, leaving/removing with the balance check, and friend invitations.
 */
@RunWith(AndroidJUnit4::class)
class FirestoreMembershipTest {

    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore
    private lateinit var repo: FirestoreSplitwiseRepository

    @Before
    fun setUp() {
        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()
        try {
            auth.useEmulator("10.0.2.2", 9099)
            firestore.useEmulator("10.0.2.2", 8080)
        } catch (_: Exception) {
            // Emulators already configured in process
        }
        auth.signOut()
        repo = FirestoreSplitwiseRepository(Firebase.auth, Firebase.firestore)
    }

    @After
    fun tearDown() {
        repo.close()
        auth.signOut()
    }

    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    private fun newEmail(prefix: String) = "${prefix}_${UUID.randomUUID().toString().take(8)}@example.com"

    private suspend fun <T> within(block: suspend () -> T): T = withTimeout(20_000) { block() }

    /** Signs up (and stays signed in as) a new user; returns their uid. */
    private suspend fun signUp(name: String, email: String): String {
        val result = repo.signUp(name, email, PASSWORD)
        assertTrue("Sign-up failed: $result", result is AuthResult.Success)
        return auth.currentUser!!.uid
    }

    private suspend fun switchTo(email: String) {
        repo.signOut()
        val result = repo.signIn(email, PASSWORD)
        assertTrue("Sign-in failed: $result", result is AuthResult.Success)
    }

    /** Marks the signed-in user's email verified in the Auth emulator, then refreshes the session and token. */
    private suspend fun verifyEmail() {
        val uid = auth.currentUser!!.uid
        withContext(Dispatchers.IO) {
            val conn = URL("http://10.0.2.2:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=any")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.doOutput = true
                conn.setRequestProperty("Authorization", "Bearer owner")
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(JSONObject().put("localId", uid).put("emailVerified", true).toString().toByteArray()) }
                assertEquals("verifying $uid", 200, conn.responseCode)
            } finally {
                conn.disconnect()
            }
        }
        assertEquals(true, repo.refreshEmailVerification().getOrThrow())
        auth.currentUser!!.getIdToken(true).await()
    }

    private suspend fun awaitInvitation(id: String, status: InvitationStatus): Invitation =
        within { repo.invitations.first { list -> list.any { it.id == id && it.status == status } } }.single { it.id == id }

    private suspend fun awaitGroup(id: String, predicate: (Group) -> Boolean = { true }): Group =
        within { repo.groups.first { list -> list.any { it.id == id && predicate(it) } } }.single { it.id == id }

    @Test
    fun groupInvite_inviteeJoinsAndSeesTheWholeGroupLedger() = runBlocking<Unit> {
        val alEmail = newEmail("al")
        val beaEmail = newEmail("bea")
        val al = signUp("Al", alEmail)
        val sam = Guest(Guest.ID_PREFIX + newId(), "Sam")

        // Al's own email and duplicates are dropped; the invitee's email is normalized.
        val group = repo.createGroup(
            Group(id = newId(), name = "Hunza", category = GroupCategory.TRIP, currency = Currencies.PKR, memberIds = emptyList(), guests = listOf(sam)),
            listOf(" ${beaEmail.uppercase()} ", beaEmail, alEmail)
        ).getOrThrow()
        assertEquals(listOf(al), group.memberIds)
        assertEquals(listOf(sam), awaitGroup(group.id).guests)

        val inviteId = Invitation.groupInviteId(group.id, beaEmail)
        val sent = awaitInvitation(inviteId, InvitationStatus.PENDING)
        assertEquals(beaEmail, sent.email)
        assertEquals("Hunza", sent.groupName)
        assertEquals(al, sent.invitedBy)
        assertEquals(1, repo.invitations.value.count { it.groupId == group.id })

        // Retrying the same create is a no-op success.
        assertTrue(repo.createGroup(group, listOf(beaEmail)).isSuccess)

        // An expense between Al and the guest: Bea will never be a participant.
        val dinner = repo.addExpense(
            Expense(newId(), group.id, "Dinner", pkr(10_000), al, listOf(Split(al, pkr(5_000)), Split(sam.id, pkr(5_000))))
        ).getOrThrow()

        repo.signOut()
        val bea = signUp("Bea", beaEmail)
        verifyEmail()
        val received = awaitInvitation(inviteId, InvitationStatus.PENDING)
        assertEquals("Al", received.inviterName)

        assertTrue(repo.acceptInvitation(inviteId).isSuccess)
        assertEquals(listOf(al, bea), awaitGroup(group.id) { bea in it.memberIds }.memberIds)
        val expenses = within { repo.expenses.first { list -> list.any { it.id == dinner.id } } }
        assertFalse(bea in expenses.single { it.id == dinner.id }.participantIds)
        // Accepted invitations leave the invitee's pending list; accepting again is a no-op success.
        within { repo.invitations.first { list -> list.none { it.id == inviteId } } }
        assertTrue(repo.acceptInvitation(inviteId).isSuccess)
        assertTrue(repo.syncState.value !is SyncState.Failed)
    }

    @Test
    fun memberWithOpenBalance_cantLeaveUntilSettled() = runBlocking<Unit> {
        val beaEmail = newEmail("bea")
        val bea = signUp("Bea", beaEmail)
        repo.signOut()
        val al = signUp("Al", newEmail("al"))
        val group = repo.addGroup(Group(id = newId(), name = "Flat", currency = Currencies.PKR, memberIds = listOf(bea))).getOrThrow()
        repo.addExpense(Expense(newId(), group.id, "Rent", pkr(20_000), al, listOf(Split(al, pkr(10_000)), Split(bea, pkr(10_000))))).getOrThrow()

        // The owner can't leave.
        assertTrue(repo.leaveGroup(group.id).exceptionOrNull()?.message.orEmpty().contains("owner"))

        switchTo(beaEmail)
        awaitGroup(group.id)
        within { repo.expenses.first { list -> list.any { it.groupId == group.id } } }
        val blocked = repo.leaveGroup(group.id)
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull()?.message.orEmpty().contains("Settle"))

        val payment = repo.addSettlement(Settlement(newId(), group.id, bea, al, pkr(10_000))).getOrThrow()
        within { repo.settlements.first { list -> list.any { it.id == payment.id } } }
        assertTrue(repo.leaveGroup(group.id).isSuccess)

        within { repo.groups.first { list -> list.none { it.id == group.id } } }
        // The group's listeners were detached without failing the sync.
        assertTrue(repo.syncState.value !is SyncState.Failed)
    }

    @Test
    fun owner_removesGuestsOnlyWithoutOpenBalance() = runBlocking<Unit> {
        val al = signUp("Al", newEmail("al"))
        val sam = Guest(Guest.ID_PREFIX + newId(), "Sam")
        val group = repo.createGroup(Group(id = newId(), name = "Picnic", currency = Currencies.PKR, memberIds = emptyList(), guests = listOf(sam)), emptyList()).getOrThrow()
        awaitGroup(group.id)
        val kai = repo.addGuest(group.id, "  Kai ").getOrThrow()
        assertEquals("Kai", kai.name)
        assertTrue(Guest.isGuestId(kai.id))
        awaitGroup(group.id) { kai in it.guests }

        val expense = repo.addExpense(Expense(newId(), group.id, "Fuel", pkr(4_000), al, listOf(Split(al, pkr(2_000)), Split(sam.id, pkr(2_000))))).getOrThrow()
        within { repo.expenses.first { list -> list.any { it.id == expense.id } } }

        assertTrue(repo.removeFromGroup(group.id, sam.id).exceptionOrNull()?.message.orEmpty().contains("Settle"))
        assertTrue(repo.removeFromGroup(group.id, kai.id).isSuccess)
        assertEquals(listOf(sam), awaitGroup(group.id) { kai !in it.guests }.guests)

        // A group expense can't involve someone outside the group.
        val outsider = repo.addExpense(Expense(newId(), group.id, "Snacks", pkr(1_000), al, listOf(Split(kai.id, pkr(1_000)))))
        assertTrue(outsider.isFailure)
    }

    @Test
    fun friendInviteToUnknownEmail_acceptedLater_makesMutualFriends() = runBlocking<Unit> {
        val alEmail = newEmail("al")
        val cyEmail = newEmail("cy")
        val al = signUp("Al", alEmail)

        val first = repo.addFriendByEmail(cyEmail)
        assertTrue("$first", first is AddFriendResult.Invited)
        val inviteId = Invitation.friendInviteId(al, cyEmail)
        assertEquals(inviteId, (first as AddFriendResult.Invited).invitation.id)
        awaitInvitation(inviteId, InvitationStatus.PENDING)
        // A duplicate invite shows the existing one.
        assertEquals(first, repo.addFriendByEmail(cyEmail.uppercase()))
        assertEquals(AddFriendResult.CannotAddSelf, repo.addFriendByEmail(alEmail))

        repo.signOut()
        val cy = signUp("Cy", cyEmail)
        verifyEmail()
        awaitInvitation(inviteId, InvitationStatus.PENDING)
        assertTrue(repo.acceptInvitation(inviteId).isSuccess)

        within { repo.currentUser.first { it != null && al in it.friendIds } }
        within { repo.members.first { list -> list.any { it.id == al && cy in it.friendIds } } }

        // A registered email is befriended directly, on both sides.
        val deeEmail = newEmail("dee")
        repo.signOut()
        val dee = signUp("Dee", deeEmail)
        switchTo(cyEmail)
        within { repo.members.first { list -> list.any { it.id == dee } } }
        val added = repo.addFriendByEmail(deeEmail)
        assertTrue("$added", added is AddFriendResult.Success && !added.isNewUser)
        within { repo.members.first { list -> list.any { it.id == dee && cy in it.friendIds } } }
        assertTrue(repo.addFriendByEmail(deeEmail) is AddFriendResult.AlreadyFriends)
    }

    @Test
    fun declineAndDelete_andReinviteAfterDelete() = runBlocking<Unit> {
        val alEmail = newEmail("al")
        val deeEmail = newEmail("dee")
        val eveEmail = newEmail("eve")
        signUp("Al", alEmail)
        val group = repo.createGroup(
            Group(id = newId(), name = "Book club", currency = Currencies.PKR, memberIds = emptyList()),
            listOf(deeEmail, eveEmail)
        ).getOrThrow()
        val deeInvite = Invitation.groupInviteId(group.id, deeEmail)
        val eveInvite = Invitation.groupInviteId(group.id, eveEmail)
        awaitInvitation(eveInvite, InvitationStatus.PENDING)

        assertTrue(repo.deleteInvitation(eveInvite).isSuccess)
        within { repo.invitations.first { list -> list.none { it.id == eveInvite } } }
        val reopened = repo.inviteToGroup(group.id, eveEmail).getOrThrow()
        assertEquals(InvitationStatus.PENDING, reopened.status)
        awaitInvitation(eveInvite, InvitationStatus.PENDING)
        assertTrue(repo.inviteToGroup(group.id, alEmail).isFailure)

        repo.signOut()
        signUp("Dee", deeEmail)
        verifyEmail()
        awaitInvitation(deeInvite, InvitationStatus.PENDING)
        assertTrue(repo.declineInvitation(deeInvite).isSuccess)
        within { repo.invitations.first { list -> list.none { it.id == deeInvite } } }
        assertTrue(repo.acceptInvitation(deeInvite).exceptionOrNull()?.message.orEmpty().contains("no longer pending"))
        assertTrue(repo.groups.value.none { it.id == group.id })

        switchTo(alEmail)
        awaitInvitation(deeInvite, InvitationStatus.DECLINED)
    }

    private companion object {
        const val PASSWORD = "pass123456"
    }
}
