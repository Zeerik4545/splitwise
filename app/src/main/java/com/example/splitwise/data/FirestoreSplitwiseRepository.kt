package com.example.splitwise.data

import com.example.splitwise.data.firebase.ExpensesSource
import com.example.splitwise.data.firebase.FirebaseIdentitySource
import com.example.splitwise.data.firebase.GroupsSource
import com.example.splitwise.data.firebase.LedgerListeners
import com.example.splitwise.data.firebase.SettlementsSource
import com.example.splitwise.data.firebase.UsersSource
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.ledger.LedgerCalculator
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
    private val ledgerCalculator = LedgerCalculator()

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

    override suspend fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Result<Group> =
        groupsSource.add(name, category, memberIds, currentUserId = currentUser.value?.id)

    override suspend fun addMember(name: String, email: String): Result<Member> = usersSource.addMember(name, email)

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult =
        usersSource.addFriendByEmail(email, nameIfNew)

    override suspend fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String?,
        notes: String
    ): Result<Expense> = expensesSource.add(title, amount, paidById, splits, category, groupId, notes)

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = expensesSource.delete(expenseId)

    override suspend fun addSettlement(
        fromMemberId: String,
        toMemberId: String,
        amount: Double,
        groupId: String?
    ): Result<Settlement> = settlementsSource.add(fromMemberId, toMemberId, amount, groupId)

    // --- Queries over the synced state ---

    override fun getMember(id: String): Member? {
        return members.value.find { it.id == id }
    }

    override fun getGroup(id: String): Group? {
        return groups.value.find { it.id == id }
    }

    override fun calculateBalances(groupId: String?): Map<String, Double> {
        return ledgerCalculator.calculateBalances(
            memberIds = members.value.map { it.id },
            expenses = expenses.value,
            settlements = settlements.value,
            groupId = groupId
        )
    }

    override fun calculateSimplifiedDebts(groupId: String?): List<Debt> {
        return ledgerCalculator.calculateSimplifiedDebts(
            memberIds = members.value.map { it.id },
            expenses = expenses.value,
            settlements = settlements.value,
            groupId = groupId
        )
    }

    override fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        val currentUserId = currentUser.value?.id ?: return emptyList()
        return expenses.value.filter { expense ->
            val involvedIds = (expense.splits.map { it.memberId } + expense.paidById).toSet()
            involvedIds.contains(currentUserId) && involvedIds.contains(friendId)
        }
    }

    override fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        val currentUserId = currentUser.value?.id ?: return emptyList()
        return settlements.value.filter { s ->
            (s.fromMemberId == currentUserId && s.toMemberId == friendId) ||
            (s.fromMemberId == friendId && s.toMemberId == currentUserId)
        }
    }

    override fun getFriendDirectBalance(friendId: String): Double {
        val currentUserId = currentUser.value?.id ?: return 0.0
        return ledgerCalculator.calculateDirectBalance(
            currentUserId = currentUserId,
            friendId = friendId,
            expenses = expenses.value,
            settlements = settlements.value
        )
    }
}
