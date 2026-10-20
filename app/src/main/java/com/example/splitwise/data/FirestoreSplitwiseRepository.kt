package com.example.splitwise.data

import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.firebase.ExpensesSource
import com.example.splitwise.data.firebase.FirebaseIdentitySource
import com.example.splitwise.data.firebase.GroupsSource
import com.example.splitwise.data.firebase.LedgerListeners
import com.example.splitwise.data.firebase.SettlementsSource
import com.example.splitwise.data.firebase.UsersSource
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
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
    private val usersSource = UsersSource(firestore, identity)
    private val groupsSource = GroupsSource(firestore)
    private val expensesSource = ExpensesSource(firestore)
    private val settlementsSource = SettlementsSource(firestore)
    private val listeners = LedgerListeners(listOf(usersSource, groupsSource, expensesSource, settlementsSource))

    override val currentUser: StateFlow<Member?> = identity.currentUser
    override val sessionState: StateFlow<SessionState> = identity.sessionState
    override val syncState: StateFlow<SyncState> = listeners.syncState
    override val members: StateFlow<List<Member>> = usersSource.members
    override val groups: StateFlow<List<Group>> = groupsSource.groups
    override val expenses: StateFlow<List<Expense>> = expensesSource.expenses
    override val settlements: StateFlow<List<Settlement>> = settlementsSource.settlements

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthState(firebaseAuth.currentUser)
    }

    init {
        auth.addAuthStateListener(authStateListener)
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
            listeners.stop()
            clearLedgerState()
            listeners.start(user.uid)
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
    override suspend fun refreshEmailVerification() = identity.refreshEmailVerification()
    override fun signOut() = identity.signOut()

    // --- Ledger writes ---

    override suspend fun addGroup(group: Group): Result<Group> = groupsSource.add(group, currentUserId())

    override suspend fun addMember(name: String, email: String): Result<Member> = usersSource.addMember(name, email)

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult =
        usersSource.addFriendByEmail(email, nameIfNew)

    override suspend fun addExpense(expense: Expense): Result<Expense> = expensesSource.add(expense, currentUserId())

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = expensesSource.delete(expenseId)

    override suspend fun addSettlement(settlement: Settlement): Result<Settlement> =
        settlementsSource.add(settlement, currentUserId())

    /** Identity comes from Firebase Auth, never from cached UI state. */
    private fun currentUserId(): String? = auth.currentUser?.uid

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

    // M4 scaffold: implemented by the data agent.
    override val invitations: StateFlow<List<Invitation>> = MutableStateFlow<List<Invitation>>(emptyList()).asStateFlow()
    override suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group> = TODO("M4 data")
    override suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit> = TODO("M4 data")
    override suspend fun addGuest(groupId: String, name: String): Result<Guest> = TODO("M4 data")
    override suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation> = TODO("M4 data")
    override suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit> = TODO("M4 data")
    override suspend fun leaveGroup(groupId: String): Result<Unit> = TODO("M4 data")
    override suspend fun acceptInvitation(invitationId: String): Result<Unit> = TODO("M4 data")
    override suspend fun declineInvitation(invitationId: String): Result<Unit> = TODO("M4 data")
    override suspend fun cancelInvitation(invitationId: String): Result<Unit> = TODO("M4 data")
}
