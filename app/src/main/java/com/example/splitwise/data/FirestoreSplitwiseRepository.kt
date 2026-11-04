package com.example.splitwise.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.splitwise.data.firebase.ExpensesSource
import com.example.splitwise.data.firebase.FirebaseIdentitySource
import com.example.splitwise.data.firebase.GroupLinksSource
import com.example.splitwise.data.firebase.GroupsSource
import com.example.splitwise.data.firebase.InvitationsSource
import com.example.splitwise.data.firebase.LOG_TAG
import com.example.splitwise.data.firebase.LedgerListeners
import com.example.splitwise.data.firebase.LiveQuery
import com.example.splitwise.data.firebase.SettlementsSource
import com.example.splitwise.data.firebase.UsersSource
import com.example.splitwise.data.firebase.existsOnServer
import com.example.splitwise.data.sync.InMemoryStore
import com.example.splitwise.data.sync.KeyValueStore
import com.example.splitwise.data.sync.OnlineOnly
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.data.sync.SyncStore
import com.example.splitwise.data.sync.onlineOnly
import com.example.splitwise.data.firebase.groupInvitation
import com.example.splitwise.data.firebase.normalizeInviteEmails
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.notifications.Push
import com.example.splitwise.notifications.RelayEvent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Firebase-backed [SplitwiseRepository]. Wires the adapters in `data/firebase/` together — identity,
 * one source per collection, and the listener coordinator — and reacts to auth-state changes.
 */
class FirestoreSplitwiseRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    // ---- M8 ----
    /** Device connectivity (ConnectivityMonitor in the app). */
    override val isOnline: StateFlow<Boolean> = MutableStateFlow(true),
    /** Where the last sync time and queued/rejected writes persist (SharedPreferences in the app). */
    keyValueStore: KeyValueStore = InMemoryStore(),
    /** Push notifications: device registration and relay events (docs/NOTIFICATIONS.md). Null: none (tests). */
    private val push: Push? = null,
) : SplitwiseRepository {

    // ---- M8 ----
    private val syncStore = SyncStore(keyValueStore)
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Every create reaches the relay once the server has it: acked now, acked after going back online, or found by
    // recheck after a restart. ponytail: if the app dies before the ack and comes back after the relay's recency
    // window (10 min after the server got it), the relay refuses it as stale and nobody is notified; the write itself
    // is safe and shows in their Activity. A write still queued on a phone that never reopens never syncs or notifies.
    private val writes = PendingWrites(appScope, { isOnline.value }, syncStore, onConfirmed = { push?.notify(RelayEvent.confirmed(it)) })
    private var recheckJob: Job? = null

    // A restored session whose profile is a tombstone (the app died mid-deletion) is finished off, push first.
    private val identity = FirebaseIdentitySource(auth, firestore, onDeletedAccount = { uid -> push?.unregister(uid, online = true) })
    private val invitationsSource = InvitationsSource(firestore, auth, writes)
    private val usersSource = UsersSource(firestore, identity, invitationsSource, writes)
    private val groupsSource = GroupsSource(firestore, writes)
    private val groupLinksSource = GroupLinksSource(firestore, groupsSource)
    private val expensesSource = ExpensesSource(firestore, writes)
    private val settlementsSource = SettlementsSource(firestore, writes)
    private val listeners = LedgerListeners(::liveQueries, syncStore)
    private val mainThread = Handler(Looper.getMainLooper())

    override val currentUser: StateFlow<Member?> = identity.currentUser
    override val sessionState: StateFlow<SessionState> = identity.sessionState
    override val syncState: StateFlow<SyncState> = listeners.syncState
    override val members: StateFlow<List<Member>> = usersSource.members
    override val groups: StateFlow<List<Group>> = groupsSource.groups
    override val groupEvents: StateFlow<List<GroupEvent>> = groupsSource.events
    override val expenses: StateFlow<List<Expense>> = expensesSource.expenses
    override val deletedExpenses: StateFlow<List<Expense>> = expensesSource.deletedExpenses // M7
    override val settlements: StateFlow<List<Settlement>> = settlementsSource.settlements
    override val invitations: StateFlow<List<Invitation>> = invitationsSource.invitations
    override val pendingIds: StateFlow<Set<String>> = listeners.pendingIds
    override val rejectedWrites: StateFlow<List<QueuedWrite>> = writes.rejected

    override fun discardRejectedWrite(id: String) = writes.discard(id)

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthState(firebaseAuth.currentUser)
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    /**
     * The listeners wanted for [userId] right now: one per collection, plus expenses, settlements and
     * the activity log of each group they belong to, plus invitations to their email once it is verified. Re-evaluated
     * when the groups change and when the verified email may have changed.
     */
    private fun liveQueries(userId: String): List<LiveQuery> {
        val groupIds = groupsSource.groups.value.map { it.id }.filter { it in groupsSource.confirmedGroupIds }
        return listOf(usersSource.liveQuery(), groupsSource.liveQuery(userId, listeners::reconcile)) +
            expensesSource.liveQueries(userId, groupIds) +
            settlementsSource.liveQueries(userId, groupIds) +
            groupsSource.eventQueries(groupIds) +
            invitationsSource.liveQueries(userId, identity.verifiedEmail)
    }

    private fun handleAuthState(user: FirebaseUser?) {
        identity.cancelProfileLoad()
        if (user == null) {
            // M8: sign-out clears this user's sync records (last sync time, queued and rejected drafts).
            listeners.activeUserId?.let(syncStore::clear)
            recheckJob?.cancel()
            writes.bind(null)
            listeners.detach()
            clearLedgerState()
            identity.markSignedOut()
            return
        }

        if (listeners.activeUserId != user.uid) {
            listeners.detach()
            clearLedgerState()
            listeners.start(user.uid)
            push?.register(user.uid)
            writes.bind(user.uid)
            recheckQueuedWrites()
        } else {
            listeners.reconcile()
        }

        identity.restoreSession(user, cached = members.value.find { it.id == user.uid })
    }

    /** M8: once online, settles writes an earlier run left waiting (their Tasks died with that process). */
    private fun recheckQueuedWrites() {
        recheckJob?.cancel()
        recheckJob = appScope.launch {
            isOnline.first { it }
            writes.recheck(
                flush = { firestore.waitForPendingWrites().await() },
                exists = { path -> firestore.document(path).existsOnServer() },
            )
        }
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
        appScope.cancel()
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

    override fun signOut() {
        val uid = auth.currentUser?.uid
        if (push == null || uid == null) return identity.signOut()
        // First, while the rules still let this user delete this device's token doc.
        appScope.launch {
            push.unregister(uid, isOnline.value)
            identity.signOut()
        }
    }

    // ---- M9 ----
    override suspend fun updateProfile(name: String) = identity.updateProfile(name)
    override suspend fun updateDefaultCurrency(code: String) = identity.updateDefaultCurrency(code)
    override fun securityInfo() = identity.securityInfo()
    override suspend fun reauthenticate(currentPassword: String) = identity.reauthenticate(currentPassword)
    override suspend fun changePassword(currentPassword: String, newPassword: String) =
        identity.changePassword(currentPassword, newPassword)

    // ---- Account deletion (docs/PLAN.md M9): server reads and writes, so refused up front offline ----
    override suspend fun deleteAccount(proof: Reauthentication): AccountDeletionResult {
        val uid = currentUserId() ?: return AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
        if (!isOnline.value) return AccountDeletionResult.Failed(PasswordChangeError.OFFLINE, dataRemoved = false)
        accountDeletionBlockers(uid, expenses.value, settlements.value).let { if (it.isNotEmpty()) return AccountDeletionResult.Blocked(it) }
        identity.reauthenticateForDeletion(proof)?.let { return it }
        // Once the batch may land, finish even if the caller goes away (a rotated screen): a tombstoned profile must
        // not stay signed in. Process death in between is caught when the session is restored (FirebaseIdentitySource).
        return withContext(NonCancellable) {
            try {
                usersSource.eraseAccount(uid)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Account deletion batch failed", e) // atomic: nothing was written
                return@withContext AccountDeletionResult.Failed(PasswordChangeError.OTHER, dataRemoved = false)
            }
            push?.unregister(uid, online = true) // while this user may still delete this device's doc
            identity.deleteSignIn()
        }
    }

    // ---- Phone lookup: server reads, so refused up front offline ----
    override suspend fun loadPhone(): Result<String?> = usersSource.phone()
    override suspend fun updatePhone(raw: String): Result<String?> = online(OnlineOnly.PHONE) { usersSource.setPhone(raw) }
    override suspend fun findUserByPhone(raw: String): Result<Member?> = online(OnlineOnly.LOOKUP) { usersSource.findByPhone(raw) }

    // --- Ledger writes ---

    override suspend fun addGroup(group: Group): Result<Group> = createGroup(group, emptyList())

    @Deprecated("M4: placeholder people are replaced by guests (addGuest) and invitations; remove once unused")
    override suspend fun addMember(name: String, email: String): Result<Member> =
        Result.failure(UnsupportedOperationException("People without an account are added as group guests or invited by email"))

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult =
        usersSource.addFriendByEmail(email)

    override suspend fun removeFriend(friendId: String): Result<Unit> =
        online(OnlineOnly.FRIEND) { usersSource.removeFriend(friendId, expenses.value, settlements.value) }

    override suspend fun addExpense(expense: Expense): Result<Expense> =
        expensesSource.add(expense, currentUserId(), groupsSource::find)

    // M8: transactions can't run offline; refused up front (onlineOnly) instead of failing late or hanging.
    override suspend fun updateExpense(updated: Expense, expectedVersion: Int, reason: String): Result<Expense> = online(OnlineOnly.EDIT) {
        expensesSource.update(updated, expectedVersion, reason, currentUserId(), groupsSource::find)
    }.onSuccess { push?.notify(RelayEvent.expenseChanged(updated.id)) }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = online(OnlineOnly.EDIT) {
        expensesSource.delete(expenseId, currentUserId(), groupsSource::find)
    }.onSuccess { push?.notify(RelayEvent.expenseChanged(expenseId)) }

    override suspend fun restoreExpense(expenseId: String): Result<Unit> = online(OnlineOnly.EDIT) {
        expensesSource.restore(expenseId, currentUserId(), groupsSource::find)
    }.onSuccess { push?.notify(RelayEvent.expenseChanged(expenseId)) }

    override suspend fun loadRevisions(expenseId: String): Result<List<ExpenseRevision>> = expensesSource.revisions(expenseId)

    override suspend fun addSettlement(settlement: Settlement): Result<Settlement> =
        settlementsSource.add(settlement, currentUserId(), expenses.value)

    // ---- M6 ----
    override suspend fun reverseSettlement(settlementId: String, reason: String): Result<Settlement> =
        settlementsSource.reverse(settlementId, reason, currentUserId())

    override suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group> {
        val emails = runCatching { normalizeInviteEmails(inviteEmails, excluded = emailsOf(group.memberIds)) }
            .getOrElse { return Result.failure(it) }
        return groupsSource.create(group, currentUserId(), myName(), emails)
    }

    override suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit> = online(OnlineOnly.GROUP) {
        groupsSource.updateDetails(groupId, name, category, currentUserId(), myName())
    }

    override suspend fun addGuest(groupId: String, name: String): Result<Guest> =
        online(OnlineOnly.GROUP) { groupsSource.addGuest(groupId, name, currentUserId(), myName()) }

    override suspend fun addToGroup(groupId: String, memberId: String): Result<Unit> =
        online(OnlineOnly.GROUP) { groupsSource.addMember(groupId, memberId, getMember(memberId)?.name, currentUserId(), myName()) }
            .onSuccess { push?.notify(RelayEvent.memberAdded(groupId, memberId)) }

    override suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation> = runCatching {
        val userId = currentUserId() ?: throw IllegalStateException("No user logged in")
        val group = groupsSource.find(groupId)
        val clean = Invitation.normalize(email)
        require(isPlausibleEmail(clean)) { "$clean isn't a valid email address" }
        require(clean != auth.currentUser?.email?.let(Invitation::normalize)) { "You can't invite yourself" }
        require(clean !in emailsOf(group.memberIds)) { "$clean is already in ${group.name}" }
        invitationsSource.send(groupInvitation(group, clean, userId, myName()))
    }

    override suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        groupsSource.remove(
            groupId, memberOrGuestId, currentUserId(), myName(), getMember(memberOrGuestId)?.name, expenses.value, settlements.value
        )
    }

    override suspend fun leaveGroup(groupId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        groupsSource.leave(groupId, currentUserId(), myName(), expenses.value, settlements.value)
    }

    override suspend fun deleteGroup(groupId: String): Result<Unit> = online(OnlineOnly.GROUP) {
        val userId = currentUserId()
        val myInvites = invitations.value.filter { it.groupId == groupId && it.invitedBy == userId }.map { it.id }
        groupsSource.delete(groupId, userId, expenses.value, settlements.value, myInvites)
    }

    override suspend fun acceptInvitation(invitationId: String): Result<Unit> =
        online(OnlineOnly.INVITATION) { invitationsSource.accept(invitationId, myName(), isMember = { getGroup(it) != null }) }

    override suspend fun declineInvitation(invitationId: String): Result<Unit> =
        online(OnlineOnly.INVITATION) { invitationsSource.decline(invitationId) }

    override suspend fun deleteInvitation(invitationId: String): Result<Unit> = invitationsSource.delete(invitationId)

    // Join links. An existing link is shared offline too; creating, resetting, previewing and joining need the server.
    override suspend fun joinLink(groupId: String): Result<String> =
        getGroup(groupId)?.joinToken?.let { Result.success(JoinLinks.url(it)) }
            ?: online(OnlineOnly.GROUP) { groupLinksSource.token(groupId, currentUserId(), reset = false).map(JoinLinks::url) }

    override suspend fun resetJoinLink(groupId: String): Result<String> = online(OnlineOnly.GROUP) {
        groupLinksSource.token(groupId, currentUserId(), reset = true).map(JoinLinks::url)
    }

    override suspend fun previewJoinLink(token: String): Result<JoinPreview> =
        online(OnlineOnly.GROUP) { groupLinksSource.preview(token, currentUserId()) }

    override suspend fun joinByLink(token: String): Result<String> =
        online(OnlineOnly.GROUP) { groupLinksSource.join(token, currentUserId(), myName()) }

    private inline fun <T> online(message: String, block: () -> Result<T>): Result<T> = onlineOnly(isOnline.value, message, block)

    /** Identity comes from Firebase Auth, never from cached UI state. */
    private fun currentUserId(): String? = auth.currentUser?.uid

    /** Snapshot for invitations ("<name> invited you") and group activity; the rules require 1–100 chars. */
    private fun myName(): String = identity.currentUser.value?.name?.trim()?.take(100)?.ifBlank { null } ?: "A friend"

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
