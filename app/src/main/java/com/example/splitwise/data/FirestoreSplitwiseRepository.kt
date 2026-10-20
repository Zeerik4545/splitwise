package com.example.splitwise.data

import android.os.Handler
import android.os.Looper
import com.example.splitwise.data.firebase.ExpensesSource
import com.example.splitwise.data.firebase.FirebaseIdentitySource
import com.example.splitwise.data.firebase.GroupsSource
import com.example.splitwise.data.firebase.InvitationsSource
import com.example.splitwise.data.firebase.LedgerListeners
import com.example.splitwise.data.firebase.LiveQuery
import com.example.splitwise.data.firebase.SettlementsSource
import com.example.splitwise.data.firebase.UsersSource
import com.example.splitwise.data.firebase.groupInvitation
import com.example.splitwise.data.firebase.normalizeInviteEmails
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.StateFlow

/**
 * Firebase-backed [SplitwiseRepository]. Wires the adapters in `data/firebase/` together — identity,
 * one source per collection, and the listener coordinator — and reacts to auth-state changes.
 */
class FirestoreSplitwiseRepository(
    private val auth: FirebaseAuth,
    firestore: FirebaseFirestore
) : SplitwiseRepository {

    private val identity = FirebaseIdentitySource(auth, firestore)
    private val invitationsSource = InvitationsSource(firestore, auth)
    private val usersSource = UsersSource(firestore, identity, invitationsSource)
    private val groupsSource = GroupsSource(firestore)
    private val expensesSource = ExpensesSource(firestore)
    private val settlementsSource = SettlementsSource(firestore)
    private val listeners = LedgerListeners(::liveQueries)
    private val mainThread = Handler(Looper.getMainLooper())

    override val currentUser: StateFlow<Member?> = identity.currentUser
    override val sessionState: StateFlow<SessionState> = identity.sessionState
    override val syncState: StateFlow<SyncState> = listeners.syncState
    override val members: StateFlow<List<Member>> = usersSource.members
    override val groups: StateFlow<List<Group>> = groupsSource.groups
    override val expenses: StateFlow<List<Expense>> = expensesSource.expenses
    override val deletedExpenses: StateFlow<List<Expense>> = expensesSource.deletedExpenses // M7
    override val settlements: StateFlow<List<Settlement>> = settlementsSource.settlements
    override val invitations: StateFlow<List<Invitation>> = invitationsSource.invitations

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthState(firebaseAuth.currentUser)
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    /**
     * The listeners wanted for [userId] right now: one per collection, plus expenses and settlements
     * of each group they belong to, plus invitations to their email once it is verified. Re-evaluated
     * when the groups change and when the verified email may have changed.
     */
    private fun liveQueries(userId: String): List<LiveQuery> {
        val groupIds = groupsSource.groups.value.map { it.id }.filter { it in groupsSource.confirmedGroupIds }
        return listOf(usersSource.liveQuery(), groupsSource.liveQuery(userId, listeners::reconcile)) +
            expensesSource.liveQueries(userId, groupIds) +
            settlementsSource.liveQueries(userId, groupIds) +
            invitationsSource.liveQueries(userId, identity.verifiedEmail)
    }

    private fun handleAuthState(user: FirebaseUser?) {
        identity.cancelProfileLoad()
        if (user == null) {
            listeners.detach()
            clearLedgerState()
            identity.markSignedOut()
            return
        }

        if (listeners.activeUserId != user.uid) {
            listeners.detach()
            clearLedgerState()
            listeners.start(user.uid)
        } else {
            listeners.reconcile()
        }

        identity.restoreSession(user, cached = members.value.find { it.id == user.uid })
    }

    /** Runs on sign-out, user switch and close, so a new session never shows the previous one's data or sync status. */
    private fun clearLedgerState() {
        listeners.resetSync()
        identity.clearCurrentUser()
        usersSource.clear()
        groupsSource.clear()
        expensesSource.clear()
        settlementsSource.clear()
        invitationsSource.clear()
    }

    override fun retrySync() = listeners.retry()

    override fun close() {
        identity.close()
        listeners.detach()
        auth.removeAuthStateListener(authStateListener)
        clearLedgerState()
    }

    // --- Identity ---

    override suspend fun signUp(name: String, email: String, password: String) = identity.signUp(name, email, password)
    override suspend fun signIn(email: String, password: String) = identity.signIn(email, password)
    override suspend fun signInWithGoogle(idToken: String) = identity.signInWithGoogle(idToken)
    override suspend fun sendPasswordReset(email: String) = identity.sendPasswordReset(email)
    override suspend fun resendVerificationEmail() = identity.resendVerificationEmail()

    // A newly verified email can now list the invitations addressed to it. Listener bookkeeping is main-thread only.
    override suspend fun refreshEmailVerification() =
        identity.refreshEmailVerification().also { mainThread.post { listeners.reconcile() } }

    override fun signOut() = identity.signOut()

    // ---- M9 ----
    override suspend fun updateProfile(name: String) = identity.updateProfile(name)
    override suspend fun updateDefaultCurrency(code: String) = identity.updateDefaultCurrency(code)
    override fun securityInfo() = identity.securityInfo()
    override suspend fun reauthenticate(currentPassword: String) = identity.reauthenticate(currentPassword)
    override suspend fun changePassword(currentPassword: String, newPassword: String) =
        identity.changePassword(currentPassword, newPassword)

    // --- Ledger writes ---

    override suspend fun addGroup(group: Group): Result<Group> = createGroup(group, emptyList())

    @Deprecated("M4: placeholder people are replaced by guests (addGuest) and invitations; remove once unused")
    override suspend fun addMember(name: String, email: String): Result<Member> =
        Result.failure(UnsupportedOperationException("People without an account are added as group guests or invited by email"))

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult =
        usersSource.addFriendByEmail(email)

    override suspend fun addExpense(expense: Expense): Result<Expense> =
        expensesSource.add(expense, currentUserId(), groupsSource::find)

    override suspend fun updateExpense(updated: Expense, expectedVersion: Int, reason: String): Result<Expense> =
        expensesSource.update(updated, expectedVersion, reason, currentUserId(), groupsSource::find)

    override suspend fun deleteExpense(expenseId: String): Result<Unit> =
        expensesSource.delete(expenseId, currentUserId(), groupsSource::find)

    override suspend fun restoreExpense(expenseId: String): Result<Unit> =
        expensesSource.restore(expenseId, currentUserId(), groupsSource::find)

    override suspend fun loadRevisions(expenseId: String): Result<List<ExpenseRevision>> = expensesSource.revisions(expenseId)

    override suspend fun addSettlement(settlement: Settlement): Result<Settlement> =
        settlementsSource.add(settlement, currentUserId())

    override suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group> {
        val emails = runCatching { normalizeInviteEmails(inviteEmails, excluded = emailsOf(group.memberIds)) }
            .getOrElse { return Result.failure(it) }
        return groupsSource.create(group, currentUserId(), inviterName(), emails)
    }

    override suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit> =
        groupsSource.updateDetails(groupId, name, category)

    override suspend fun addGuest(groupId: String, name: String): Result<Guest> = groupsSource.addGuest(groupId, name)

    override suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation> = runCatching {
        val userId = currentUserId() ?: throw IllegalStateException("No user logged in")
        val group = groupsSource.find(groupId)
        val clean = Invitation.normalize(email)
        require(isPlausibleEmail(clean)) { "$clean isn't a valid email address" }
        require(clean != auth.currentUser?.email?.let(Invitation::normalize)) { "You can't invite yourself" }
        require(clean !in emailsOf(group.memberIds)) { "$clean is already in ${group.name}" }
        invitationsSource.send(groupInvitation(group, clean, userId, inviterName()))
    }

    override suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit> =
        groupsSource.remove(groupId, memberOrGuestId, currentUserId(), expenses.value, settlements.value)

    override suspend fun leaveGroup(groupId: String): Result<Unit> =
        groupsSource.leave(groupId, currentUserId(), expenses.value, settlements.value)

    override suspend fun acceptInvitation(invitationId: String): Result<Unit> = invitationsSource.accept(invitationId)

    override suspend fun declineInvitation(invitationId: String): Result<Unit> = invitationsSource.decline(invitationId)

    override suspend fun cancelInvitation(invitationId: String): Result<Unit> = invitationsSource.cancel(invitationId)

    /** Identity comes from Firebase Auth, never from cached UI state. */
    private fun currentUserId(): String? = auth.currentUser?.uid

    /** Snapshot for invitations ("<name> invited you"); the rules require 1–100 chars. */
    private fun inviterName(): String = identity.currentUser.value?.name?.trim()?.take(100)?.ifBlank { null } ?: "A friend"

    /** Normalized emails of [memberIds] (as far as profiles are loaded) and of the signed-in user: not invitable. */
    private fun emailsOf(memberIds: List<String>): Set<String> =
        (memberIds.mapNotNull { getMember(it)?.email } + listOfNotNull(auth.currentUser?.email))
            .map(Invitation::normalize).filter { it.isNotEmpty() }.toSet()

    // --- Queries over the synced state ---

    override fun getMember(id: String): Member? {
        return members.value.find { it.id == id }
    }

    override fun getGroup(id: String): Group? {
        return groups.value.find { it.id == id }
    }

    override fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        val currentUserId = currentUser.value?.id ?: return emptyList()
        return expenses.value.sharedWith(currentUserId, friendId)
    }

    override fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        val currentUserId = currentUser.value?.id ?: return emptyList()
        return settlements.value.sharedWith(currentUserId, friendId)
    }
}
