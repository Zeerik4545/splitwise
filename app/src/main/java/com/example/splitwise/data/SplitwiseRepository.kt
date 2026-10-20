package com.example.splitwise.data

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.financial.CurrencyUtils
import com.example.splitwise.domain.ledger.LedgerCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

sealed class AddFriendResult {
    data class Success(val friend: Member, val isNewUser: Boolean) : AddFriendResult()
    data class AlreadyFriends(val friend: Member) : AddFriendResult()
    object CannotAddSelf : AddFriendResult()
    object InvalidEmail : AddFriendResult()
    data class Error(val message: String) : AddFriendResult()
}

sealed class AuthResult {
    data class Success(val member: Member) : AuthResult()
    data class Error(val message: String) : AuthResult()
    /** User backed out of an interactive flow (e.g. closed the Google account picker). Show nothing. */
    object Cancelled : AuthResult()
}

/** Drives the top-level gate: launch screen → auth flow → verify email → app. */
sealed interface SessionState {
    /** Firebase is still restoring the persisted session; never render signed-out UI yet. */
    object Restoring : SessionState
    object SignedOut : SessionState
    data class SignedIn(val member: Member, val isEmailVerified: Boolean) : SessionState
}

/** Identity/session operations. Kept separate from ledger access so auth can evolve independently. */
interface AuthenticationRepository {
    val currentUser: StateFlow<Member?>
    val sessionState: StateFlow<SessionState>

    /** Creates the account and sends a verification email. */
    suspend fun signUp(name: String, email: String, password: String): AuthResult
    suspend fun signIn(email: String, password: String): AuthResult
    /** Exchanges a Google ID token (from Credential Manager) for a Firebase session. */
    suspend fun signInWithGoogle(idToken: String): AuthResult
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun resendVerificationEmail(): Result<Unit>
    /** Reloads the Firebase user; returns the fresh verified flag and updates [sessionState]. */
    suspend fun refreshEmailVerification(): Result<Boolean>
    fun signOut()
}

/** Health of the realtime ledger data, so screens can tell loading, offline and failure apart from empty. */
sealed interface SyncState {
    /** No snapshot received yet for the current session. */
    object Loading : SyncState
    /** Data is usable. [fromCache] = served from the local cache (offline or not yet confirmed by the server). */
    data class Synced(val fromCache: Boolean, val lastSyncedAt: Long?) : SyncState
    /** A listener failed. [permissionDenied] = the user lost access (rules rejected the query). */
    data class Failed(val message: String, val permissionDenied: Boolean) : SyncState
}

/** Shared-ledger reads, writes, and queries. */
interface LedgerRepository {
    val syncState: StateFlow<SyncState>
    /** Re-attaches realtime listeners after a failure. */
    fun retrySync()
    val members: StateFlow<List<Member>>
    val groups: StateFlow<List<Group>>
    val expenses: StateFlow<List<Expense>>
    val settlements: StateFlow<List<Settlement>>

    suspend fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Result<Group>
    suspend fun addMember(name: String, email: String = ""): Result<Member>
    suspend fun addFriendByEmail(email: String, nameIfNew: String = ""): AddFriendResult
    suspend fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String? = null,
        notes: String = ""
    ): Result<Expense>
    suspend fun deleteExpense(expenseId: String): Result<Unit>
    suspend fun addSettlement(fromMemberId: String, toMemberId: String, amount: Double, groupId: String? = null): Result<Settlement>

    fun getMember(id: String): Member?
    fun getGroup(id: String): Group?
    fun calculateBalances(groupId: String? = null): Map<String, Double>
    fun calculateSimplifiedDebts(groupId: String? = null): List<Debt>
    fun getSharedExpensesWithFriend(friendId: String): List<Expense>
    fun getFriendDirectBalance(friendId: String): Double
    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement>
}

/**
 * Compatibility facade for the current single-backend implementation.
 *
 * Presentation code depends on the focused parent contracts; the facade lets one implementation
 * provide both until authentication and ledger storage are split into separate adapters.
 */
interface SplitwiseRepository : AuthenticationRepository, LedgerRepository {
    fun close() = Unit
}

private val plausibleEmail = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Basic shape check (x@y.z) shared by both repositories; the backend is the real validator. */
internal fun isPlausibleEmail(email: String): Boolean = plausibleEmail.matches(email)

class DefaultSplitwiseRepository : SplitwiseRepository {

    private val ledgerCalculator = LedgerCalculator()

    private val userMe = Member(
        id = "user_me",
        name = "Alex",
        email = "alex@example.com",
        avatarColorHex = 0xFF1CC29F,
        isCurrentUser = true,
        friendIds = listOf("user_sarah", "user_david", "user_emma", "user_michael")
    )

    private val memberSarah = Member(
        id = "user_sarah",
        name = "Sarah Chen",
        email = "sarah.chen@example.com",
        avatarColorHex = 0xFFE91E63,
        friendIds = listOf("user_me")
    )

    private val memberDavid = Member(
        id = "user_david",
        name = "David Kim",
        email = "david.kim@example.com",
        avatarColorHex = 0xFF3F51B5,
        friendIds = listOf("user_me")
    )

    private val memberEmma = Member(
        id = "user_emma",
        name = "Emma Watson",
        email = "emma.w@example.com",
        avatarColorHex = 0xFFFF9800,
        friendIds = listOf("user_me")
    )

    private val memberMichael = Member(
        id = "user_michael",
        name = "Michael Brown",
        email = "michael.b@example.com",
        avatarColorHex = 0xFF9C27B0,
        friendIds = listOf("user_me")
    )

    private val initialMembers = listOf(userMe, memberSarah, memberDavid, memberEmma, memberMichael)

    private val initialGroups = listOf(
        Group(
            id = "group_tokyo",
            name = "Trip to Tokyo 🇯🇵",
            category = GroupCategory.TRIP,
            memberIds = listOf(userMe.id, memberSarah.id, memberDavid.id)
        ),
        Group(
            id = "group_apt",
            name = "Apartment 4B 🏠",
            category = GroupCategory.HOME,
            memberIds = listOf(userMe.id, memberDavid.id, memberEmma.id)
        ),
        Group(
            id = "group_bbq",
            name = "Weekend BBQ 🍖",
            category = GroupCategory.OTHER,
            memberIds = listOf(userMe.id, memberSarah.id, memberEmma.id, memberMichael.id)
        )
    )

    private val initialExpenses = listOf(
        Expense(
            id = "exp_1",
            groupId = "group_tokyo",
            title = "Sushi Dinner at Shibuya",
            totalAmount = 120.0,
            paidById = userMe.id,
            splits = listOf(
                Split(userMe.id, 40.0),
                Split(memberSarah.id, 40.0),
                Split(memberDavid.id, 40.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = System.currentTimeMillis() - 86400000L * 2
        ),
        Expense(
            id = "exp_2",
            groupId = "group_tokyo",
            title = "Bullet Train to Kyoto",
            totalAmount = 210.0,
            paidById = memberSarah.id,
            splits = listOf(
                Split(userMe.id, 70.0),
                Split(memberSarah.id, 70.0),
                Split(memberDavid.id, 70.0)
            ),
            category = ExpenseCategory.TRANSPORT,
            timestamp = System.currentTimeMillis() - 86400000L
        ),
        Expense(
            id = "exp_3",
            groupId = "group_apt",
            title = "High-speed Fiber Internet",
            totalAmount = 90.0,
            paidById = memberDavid.id,
            splits = listOf(
                Split(userMe.id, 30.0),
                Split(memberDavid.id, 30.0),
                Split(memberEmma.id, 30.0)
            ),
            category = ExpenseCategory.RENT_AND_UTILITIES,
            timestamp = System.currentTimeMillis() - 86400000L * 3
        ),
        Expense(
            id = "exp_4",
            groupId = "group_apt",
            title = "Trader Joe's Grocery Run",
            totalAmount = 75.0,
            paidById = userMe.id,
            splits = listOf(
                Split(userMe.id, 25.0),
                Split(memberDavid.id, 25.0),
                Split(memberEmma.id, 25.0)
            ),
            category = ExpenseCategory.GROCERIES,
            timestamp = System.currentTimeMillis() - 86400000L * 4
        ),
        Expense(
            id = "exp_5",
            groupId = "group_bbq",
            title = "BBQ Ribs & Grill Charcoal",
            totalAmount = 88.0,
            paidById = memberMichael.id,
            splits = listOf(
                Split(userMe.id, 22.0),
                Split(memberSarah.id, 22.0),
                Split(memberEmma.id, 22.0),
                Split(memberMichael.id, 22.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = System.currentTimeMillis() - 3600000L * 5
        ),
        // Direct 1-on-1 expense with friend Sarah
        Expense(
            id = "exp_6",
            groupId = null, // Direct friend expense
            title = "Blue Bottle Coffee",
            totalAmount = 14.0,
            paidById = userMe.id,
            splits = listOf(
                Split(userMe.id, 7.0),
                Split(memberSarah.id, 7.0)
            ),
            category = ExpenseCategory.FOOD_AND_DRINKS,
            timestamp = System.currentTimeMillis() - 3600000L * 2
        )
    )

    private val _members = MutableStateFlow(initialMembers)
    override val members: StateFlow<List<Member>> = _members.asStateFlow()

    private val _groups = MutableStateFlow(initialGroups)
    override val groups: StateFlow<List<Group>> = _groups.asStateFlow()

    private val _expenses = MutableStateFlow(initialExpenses)
    override val expenses: StateFlow<List<Expense>> = _expenses.asStateFlow()

    private val _settlements = MutableStateFlow<List<Settlement>>(emptyList())
    override val settlements: StateFlow<List<Settlement>> = _settlements.asStateFlow()

    private val _currentUser = MutableStateFlow<Member?>(userMe)
    override val currentUser: StateFlow<Member?> = _currentUser.asStateFlow()

    // In-memory data is always in sync; tests can force other states with setSyncStateForTest.
    private val syncedAt = System.currentTimeMillis()
    private val _syncState = MutableStateFlow<SyncState>(SyncState.Synced(fromCache = false, lastSyncedAt = syncedAt))
    override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()
    override fun retrySync() {
        _syncState.value = SyncState.Synced(fromCache = false, lastSyncedAt = syncedAt)
    }

    /** Test-only: puts the fake into Loading / offline / Failed so UI tests can exercise those states. */
    internal fun setSyncStateForTest(state: SyncState) {
        _syncState.value = state
    }

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.SignedIn(userMe, isEmailVerified = true))
    override val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    /** Single write path so [currentUser] and [sessionState] never disagree. Keeps the verified flag unless given. */
    private fun setCurrentUser(
        member: Member?,
        verified: Boolean = (_sessionState.value as? SessionState.SignedIn)?.isEmailVerified ?: true
    ) {
        _currentUser.value = member
        _sessionState.value = if (member == null) SessionState.SignedOut else SessionState.SignedIn(member, verified)
    }

    /** Fake convention: [idToken] is the Google account's email address. */
    override suspend fun signInWithGoogle(idToken: String): AuthResult {
        val cleanEmail = idToken.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Google sign-in failed. Please try again.")
        }
        val existing = _members.value.find { it.email.equals(cleanEmail, ignoreCase = true) }
        val member = existing?.copy(isCurrentUser = true) ?: Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
            email = cleanEmail,
            avatarColorHex = 0xFF3F51B5,
            isCurrentUser = true
        ).also { _members.value = _members.value + it }
        setCurrentUser(member, verified = true)
        return AuthResult.Success(member)
    }

    /** Succeeds for any well-formed email so the result never reveals whether an account exists. */
    override suspend fun sendPasswordReset(email: String): Result<Unit> =
        if (isPlausibleEmail(email.trim().lowercase())) Result.success(Unit)
        else Result.failure(IllegalArgumentException("Please enter a valid email address"))

    override suspend fun resendVerificationEmail(): Result<Unit> =
        if (_currentUser.value != null) Result.success(Unit)
        else Result.failure(IllegalStateException("No user logged in"))

    /** Simulates the user having clicked the verification link. */
    override suspend fun refreshEmailVerification(): Result<Boolean> {
        val current = _currentUser.value ?: return Result.failure(IllegalStateException("No user logged in"))
        setCurrentUser(current, verified = true)
        return Result.success(true)
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthResult {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) {
            return AuthResult.Error("Please enter your name")
        }
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }
        val existing = _members.value.find { it.email.lowercase() == cleanEmail }
        if (existing != null) {
            return AuthResult.Error("An account with this email already exists")
        }

        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF3F51B5)
        val newMember = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = cleanName,
            email = cleanEmail,
            avatarColorHex = colors.random(),
            isCurrentUser = true
        )
        _members.value = _members.value + newMember
        setCurrentUser(newMember, verified = false)
        return AuthResult.Success(newMember)
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isPlausibleEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }
        val existing = _members.value.find { it.email.equals(cleanEmail, ignoreCase = true) }
        return if (existing != null) {
            val updated = existing.copy(isCurrentUser = true)
            setCurrentUser(updated, verified = true)
            AuthResult.Success(updated)
        } else {
            AuthResult.Error("No account found with this email")
        }
    }

    override fun signOut() {
        setCurrentUser(null)
    }

    override suspend fun addGroup(
        name: String,
        category: GroupCategory,
        memberIds: List<String>
    ): Result<Group> = runCatching {
        val currentId = _currentUser.value?.id
        val allMemberIds = if (currentId != null) {
            (memberIds + currentId).distinct()
        } else {
            memberIds.distinct()
        }
        val newGroup = Group(
            id = "group_" + UUID.randomUUID().toString().take(8),
            name = name,
            category = category,
            memberIds = allMemberIds
        )
        _groups.value = listOf(newGroup) + _groups.value
        newGroup
    }

    override suspend fun addMember(name: String, email: String): Result<Member> = runCatching {
        val current = _currentUser.value
        val cleanEmail = email.trim().lowercase()
        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722)
        val newMember = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            email = cleanEmail,
            avatarColorHex = colors.random(),
            friendIds = if (current != null) listOf(current.id) else emptyList()
        )
        _members.value = _members.value + newMember
        if (current != null) {
            val updated = current.copy(friendIds = (current.friendIds + newMember.id).distinct())
            setCurrentUser(updated)
            _members.value = _members.value.map { if (it.id == current.id) updated else it }
        }
        newMember
    }

    override suspend fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult {
        val current = _currentUser.value ?: return AddFriendResult.Error("No user logged in")
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return AddFriendResult.InvalidEmail
        }
        if (cleanEmail == current.email.trim().lowercase()) {
            return AddFriendResult.CannotAddSelf
        }
        val existing = _members.value.find { it.email.trim().lowercase() == cleanEmail }
        return if (existing != null) {
            if (current.friendIds.contains(existing.id)) {
                AddFriendResult.AlreadyFriends(existing)
            } else {
                val updatedCurrent = current.copy(friendIds = (current.friendIds + existing.id).distinct())
                val updatedFriend = existing.copy(friendIds = (existing.friendIds + current.id).distinct())
                setCurrentUser(updatedCurrent)
                _members.value = _members.value.map { m ->
                    when (m.id) {
                        current.id -> updatedCurrent
                        existing.id -> updatedFriend
                        else -> m
                    }
                }
                AddFriendResult.Success(existing, isNewUser = false)
            }
        } else {
            val friendName = if (nameIfNew.isNotBlank()) nameIfNew.trim() else cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
            val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722)
            val newMember = Member(
                id = "user_" + UUID.randomUUID().toString().take(8),
                name = friendName,
                email = cleanEmail,
                avatarColorHex = colors.random(),
                friendIds = listOf(current.id)
            )
            val updatedCurrent = current.copy(friendIds = (current.friendIds + newMember.id).distinct())
            setCurrentUser(updatedCurrent)
            _members.value = _members.value.map { if (it.id == current.id) updatedCurrent else it } + newMember
            AddFriendResult.Success(newMember, isNewUser = true)
        }
    }

    override suspend fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String?,
        notes: String
    ): Result<Expense> = runCatching {
        val validation = CurrencyUtils.validateSplits(amount, splits)
        require(validation.isSuccess) { validation.exceptionOrNull()?.message ?: "Invalid expense splits" }
        require(title.isNotBlank()) { "Expense title cannot be blank" }

        val newExpense = Expense(
            id = "exp_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            title = title.trim(),
            totalAmount = CurrencyUtils.toDecimal(CurrencyUtils.toCents(amount)),
            paidById = paidById,
            splits = splits,
            category = category,
            timestamp = System.currentTimeMillis(),
            notes = notes
        )
        _expenses.value = listOf(newExpense) + _expenses.value
        newExpense
    }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = runCatching {
        _expenses.value = _expenses.value.filterNot { it.id == expenseId }
    }

    override suspend fun addSettlement(
        fromMemberId: String,
        toMemberId: String,
        amount: Double,
        groupId: String?
    ): Result<Settlement> = runCatching {
        require(amount > 0.0 && !amount.isNaN() && !amount.isInfinite()) { "Settlement amount must be greater than zero" }
        require(fromMemberId != toMemberId) { "Cannot settle up with oneself" }

        val newSettlement = Settlement(
            id = "settle_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            fromMemberId = fromMemberId,
            toMemberId = toMemberId,
            amount = CurrencyUtils.toDecimal(CurrencyUtils.toCents(amount)),
            timestamp = System.currentTimeMillis()
        )
        _settlements.value = listOf(newSettlement) + _settlements.value
        newSettlement
    }

    override fun getMember(id: String): Member? {
        return _members.value.find { it.id == id }
    }

    override fun getGroup(id: String): Group? {
        return _groups.value.find { it.id == id }
    }

    override fun calculateBalances(groupId: String?): Map<String, Double> {
        return ledgerCalculator.calculateBalances(
            memberIds = _members.value.map { it.id },
            expenses = _expenses.value,
            settlements = _settlements.value,
            groupId = groupId
        )
    }

    override fun calculateSimplifiedDebts(groupId: String?): List<Debt> {
        return ledgerCalculator.calculateSimplifiedDebts(
            memberIds = _members.value.map { it.id },
            expenses = _expenses.value,
            settlements = _settlements.value,
            groupId = groupId
        )
    }

    override fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        val currentUserId = _currentUser.value?.id ?: return emptyList()
        return _expenses.value.filter { expense ->
            val involvedIds = (expense.splits.map { it.memberId } + expense.paidById).toSet()
            involvedIds.contains(currentUserId) && involvedIds.contains(friendId)
        }
    }

    override fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        val currentUserId = _currentUser.value?.id ?: return emptyList()
        return _settlements.value.filter { s ->
            (s.fromMemberId == currentUserId && s.toMemberId == friendId) ||
            (s.fromMemberId == friendId && s.toMemberId == currentUserId)
        }
    }

    override fun getFriendDirectBalance(friendId: String): Double {
        val currentUserId = _currentUser.value?.id ?: return 0.0
        return ledgerCalculator.calculateDirectBalance(
            currentUserId = currentUserId,
            friendId = friendId,
            expenses = _expenses.value,
            settlements = _settlements.value
        )
    }
}
