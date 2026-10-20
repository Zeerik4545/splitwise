package com.example.splitwise.data

import android.util.Log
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.round

class FirestoreSplitwiseRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : SplitwiseRepository {

    private val TAG = "FirestoreSplitwise"
    private val ledgerCalculator = LedgerCalculator()

    private val _members = MutableStateFlow<List<Member>>(emptyList())
    override val members: StateFlow<List<Member>> = _members.asStateFlow()

    private val _groups = MutableStateFlow<List<Group>>(emptyList())
    override val groups: StateFlow<List<Group>> = _groups.asStateFlow()

    private val _expenses = MutableStateFlow<List<Expense>>(emptyList())
    override val expenses: StateFlow<List<Expense>> = _expenses.asStateFlow()

    private val _settlements = MutableStateFlow<List<Settlement>>(emptyList())
    override val settlements: StateFlow<List<Settlement>> = _settlements.asStateFlow()

    private val _currentUser = MutableStateFlow<Member?>(null)
    override val currentUser: StateFlow<Member?> = _currentUser.asStateFlow()

    // M1 scaffold: driven by the auth state listener once the auth-data agent implements it.
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Restoring)
    override val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    // M1 scaffold: implemented by the auth-data agent.
    override suspend fun signInWithGoogle(idToken: String): AuthResult = TODO("M1 auth-data")
    override suspend fun sendPasswordReset(email: String): Result<Unit> = TODO("M1 auth-data")
    override suspend fun resendVerificationEmail(): Result<Unit> = TODO("M1 auth-data")
    override suspend fun refreshEmailVerification(): Result<Boolean> = TODO("M1 auth-data")

    private var membersListener: ListenerRegistration? = null
    private var groupsListener: ListenerRegistration? = null
    private var expensesListener: ListenerRegistration? = null
    private var settlementsListener: ListenerRegistration? = null
    private var activeUserId: String? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthState(firebaseAuth.currentUser)
    }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    private fun handleAuthState(user: FirebaseUser?) {
        if (user == null) {
            activeUserId = null
            stopRealtimeListeners()
            clearLedgerState()
            return
        }

        if (activeUserId != user.uid) {
            stopRealtimeListeners()
            clearLedgerState()
            activeUserId = user.uid
            listenToFirestoreRealtime()
        }

        val found = _members.value.find { it.id == user.uid }
        if (found != null) {
            _currentUser.value = found.copy(isCurrentUser = true)
            return
        }

        firestore.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (auth.currentUser?.uid != user.uid) return@addOnSuccessListener
                val name = (if (doc.exists()) doc.getString("name") else null) ?: (user.displayName ?: user.email?.substringBefore("@") ?: "User")
                val email = (if (doc.exists()) doc.getString("email") else null) ?: (user.email ?: "")
                val color = (if (doc.exists()) doc.getLong("avatarColorHex") else null) ?: 0xFF155EEF
                @Suppress("UNCHECKED_CAST")
                val friendIds = (if (doc.exists()) doc.get("friendIds") as? List<String> else null) ?: emptyList()
                _currentUser.value = Member(
                    id = user.uid,
                    name = name,
                    email = email,
                    avatarColorHex = color,
                    isCurrentUser = true,
                    friendIds = friendIds
                )
            }
            .addOnFailureListener { error ->
                Log.e(TAG, "Unable to load authenticated user profile", error)
            }
    }

    private fun listenToFirestoreRealtime() {
        val userId = activeUserId ?: error("Realtime listeners require an authenticated user")
        if (membersListener != null) return

        // 1. Members
        membersListener = firestore.collection("users").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "Error listening to users", error)
                return@addSnapshotListener
            }
            if (snapshot != null) {
                val list = snapshot.documents.mapNotNull { doc ->
                    try {
                        val id = doc.getString("id") ?: doc.id
                        val name = doc.getString("name") ?: return@mapNotNull null
                        val email = doc.getString("email") ?: ""
                        val color = doc.getLong("avatarColorHex") ?: 0xFF1CC29F
                        @Suppress("UNCHECKED_CAST")
                        val friendIds = (doc.get("friendIds") as? List<String>) ?: emptyList()
                        val isCurrent = auth.currentUser?.uid == id
                        Member(id = id, name = name, email = email, avatarColorHex = color, isCurrentUser = isCurrent, friendIds = friendIds)
                    } catch (e: Exception) {
                        null
                    }
                }
                _members.value = list

                // Resolve current user based on active Firebase Auth session
                val currentUid = auth.currentUser?.uid
                if (currentUid != null) {
                    val found = list.find { it.id == currentUid }
                    if (found != null) {
                        _currentUser.value = found.copy(isCurrentUser = true)
                    }
                } else {
                    _currentUser.value = null
                }
            }
        }

        // 2. Groups (scoped to groups where current user is a member)
        groupsListener = firestore.collection("groups")
            .whereArrayContains("memberIds", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to groups", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val name = doc.getString("name") ?: return@mapNotNull null
                            val catStr = doc.getString("category") ?: GroupCategory.OTHER.name
                            val category = try { GroupCategory.valueOf(catStr) } catch (e: Exception) { GroupCategory.OTHER }
                            @Suppress("UNCHECKED_CAST")
                            val memberIds = (doc.get("memberIds") as? List<String>) ?: emptyList()
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            Group(id = id, name = name, category = category, memberIds = memberIds, createdAt = createdAt)
                        } catch (e: Exception) {
                            null
                        }
                    }
                    _groups.value = list
                }
            }

        // 3. Expenses (scoped to expenses where current user is a participant)
        expensesListener = firestore.collection("expenses")
            .whereArrayContains("participantIds", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to expenses", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val groupId = doc.getString("groupId")
                            val title = doc.getString("title") ?: return@mapNotNull null
                            val totalAmount = doc.getDouble("totalAmount") ?: 0.0
                            val paidById = doc.getString("paidById") ?: return@mapNotNull null
                            val catStr = doc.getString("category") ?: ExpenseCategory.OTHER.name
                            val category = try { ExpenseCategory.valueOf(catStr) } catch (e: Exception) { ExpenseCategory.OTHER }
                            val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                            val notes = doc.getString("notes") ?: ""

                            @Suppress("UNCHECKED_CAST")
                            val rawSplits = doc.get("splits") as? List<Map<String, Any>> ?: emptyList()
                            val splits = rawSplits.mapNotNull { s ->
                                val mId = s["memberId"] as? String ?: return@mapNotNull null
                                val amt = (s["amount"] as? Number)?.toDouble() ?: 0.0
                                Split(memberId = mId, amount = amt)
                            }

                            Expense(
                                id = id,
                                groupId = groupId,
                                title = title,
                                totalAmount = totalAmount,
                                paidById = paidById,
                                splits = splits,
                                category = category,
                                timestamp = timestamp,
                                notes = notes
                            )
                        } catch (e: Exception) {
                            null
                        }
                    }.sortedByDescending { it.timestamp }
                    _expenses.value = list
                }
            }

        // 4. Settlements (scoped to settlements where current user is a participant)
        settlementsListener = firestore.collection("settlements")
            .whereArrayContains("participantIds", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to settlements", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val groupId = doc.getString("groupId")
                            val fromId = doc.getString("fromMemberId") ?: return@mapNotNull null
                            val toId = doc.getString("toMemberId") ?: return@mapNotNull null
                            val amount = doc.getDouble("amount") ?: 0.0
                            val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                            Settlement(id = id, groupId = groupId, fromMemberId = fromId, toMemberId = toId, amount = amount, timestamp = timestamp)
                        } catch (e: Exception) {
                            null
                        }
                    }.sortedByDescending { it.timestamp }
                    _settlements.value = list
                }
            }
    }

    private fun stopRealtimeListeners() {
        membersListener?.remove()
        groupsListener?.remove()
        expensesListener?.remove()
        settlementsListener?.remove()
        membersListener = null
        groupsListener = null
        expensesListener = null
        settlementsListener = null
    }

    private fun clearLedgerState() {
        _currentUser.value = null
        _members.value = emptyList()
        _groups.value = emptyList()
        _expenses.value = emptyList()
        _settlements.value = emptyList()
    }

    override fun close() {
        stopRealtimeListeners()
        auth.removeAuthStateListener(authStateListener)
        activeUserId = null
        clearLedgerState()
    }

    override suspend fun signUp(name: String, email: String, password: String): AuthResult {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) {
            return AuthResult.Error("Please enter your full name")
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters")
        }

        return try {
            val authResult = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: return AuthResult.Error("Failed to create user account")

            try {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                user.updateProfile(profileUpdates).await()
            } catch (e: Exception) {
                Log.w(TAG, "Could not update display name in Firebase Auth", e)
            }

            val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF155EEF)
            val newMember = Member(
                id = user.uid,
                name = cleanName,
                email = cleanEmail,
                avatarColorHex = colors.random(),
                isCurrentUser = true,
                friendIds = emptyList()
            )

            val map = hashMapOf(
                "id" to newMember.id,
                "name" to newMember.name,
                "email" to newMember.email,
                "avatarColorHex" to newMember.avatarColorHex,
                "friendIds" to newMember.friendIds,
                "createdAt" to System.currentTimeMillis()
            )
            firestore.collection("users").document(newMember.id).set(map).await()

            _currentUser.value = newMember
            AuthResult.Success(newMember)
        } catch (e: FirebaseAuthWeakPasswordException) {
            AuthResult.Error(e.reason ?: "Password is too weak. Please use at least 6 characters.")
        } catch (e: FirebaseAuthUserCollisionException) {
            AuthResult.Error("An account with this email already exists. Please log in instead.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("The email address is improperly formatted.")
        } catch (e: Exception) {
            Log.e(TAG, "Signup failed", e)
            AuthResult.Error(e.localizedMessage ?: "Failed to create account. Please try again.")
        }
    }

    override suspend fun signIn(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return AuthResult.Error("Please enter a valid email address")
        }
        if (password.isBlank()) {
            return AuthResult.Error("Please enter your password")
        }

        return try {
            val authResult = auth.signInWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: return AuthResult.Error("Authentication failed")

            val doc = firestore.collection("users").document(user.uid).get().await()
            val member = if (doc.exists()) {
                val id = doc.getString("id") ?: user.uid
                val name = doc.getString("name") ?: (user.displayName ?: cleanEmail.substringBefore("@"))
                val userEmail = doc.getString("email") ?: cleanEmail
                val color = doc.getLong("avatarColorHex") ?: 0xFF155EEF
                @Suppress("UNCHECKED_CAST")
                val friendIds = (doc.get("friendIds") as? List<String>) ?: emptyList()
                Member(id = id, name = name, email = userEmail, avatarColorHex = color, isCurrentUser = true, friendIds = friendIds)
            } else {
                val name = user.displayName?.ifBlank { null } ?: cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                val newMember = Member(
                    id = user.uid,
                    name = name,
                    email = cleanEmail,
                    avatarColorHex = 0xFF155EEF,
                    isCurrentUser = true,
                    friendIds = emptyList()
                )
                firestore.collection("users").document(user.uid).set(
                    mapOf(
                        "id" to newMember.id,
                        "name" to newMember.name,
                        "email" to newMember.email,
                        "avatarColorHex" to newMember.avatarColorHex,
                        "friendIds" to emptyList<String>(),
                        "createdAt" to System.currentTimeMillis()
                    )
                ).await()
                newMember
            }

            _currentUser.value = member
            AuthResult.Success(member)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            AuthResult.Error("Incorrect email or password. Please try again.")
        } catch (e: FirebaseAuthInvalidUserException) {
            AuthResult.Error("No account found with this email. Please sign up.")
        } catch (e: Exception) {
            Log.e(TAG, "Sign-in failed", e)
            AuthResult.Error(e.localizedMessage ?: "Failed to log in. Please check your credentials.")
        }
    }

    override fun signOut() {
        try {
            auth.signOut()
        } catch (e: Exception) {
            Log.e(TAG, "Error signing out", e)
        }
        _currentUser.value = null
    }

    override suspend fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Result<Group> = runCatching {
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
        val map = hashMapOf(
            "id" to newGroup.id,
            "name" to newGroup.name,
            "category" to newGroup.category.name,
            "memberIds" to newGroup.memberIds,
            "createdAt" to newGroup.createdAt
        )
        firestore.collection("groups").document(newGroup.id).set(map).await()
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
        val map = hashMapOf(
            "id" to newMember.id,
            "name" to newMember.name,
            "email" to newMember.email,
            "avatarColorHex" to newMember.avatarColorHex,
            "friendIds" to newMember.friendIds,
            "creatorId" to (current?.id ?: "")
        )
        firestore.collection("users").document(newMember.id).set(map).await()
        if (current != null) {
            val updatedFriendIds = (current.friendIds + newMember.id).distinct()
            firestore.collection("users").document(current.id).update("friendIds", updatedFriendIds).await()
            _currentUser.value = current.copy(friendIds = updatedFriendIds)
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

        return try {
            val existing = _members.value.find { it.email.trim().lowercase() == cleanEmail }
            if (existing != null) {
                if (current.friendIds.contains(existing.id)) {
                    AddFriendResult.AlreadyFriends(existing)
                } else {
                    val updatedCurrentFriendIds = (current.friendIds + existing.id).distinct()
                    firestore.collection("users").document(current.id).update("friendIds", updatedCurrentFriendIds).await()

                    val updatedCurrent = current.copy(friendIds = updatedCurrentFriendIds)
                    _currentUser.value = updatedCurrent
                    _members.value = _members.value.map { m ->
                        if (m.id == current.id) updatedCurrent else m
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
                val map = hashMapOf(
                    "id" to newMember.id,
                    "name" to newMember.name,
                    "email" to newMember.email,
                    "avatarColorHex" to newMember.avatarColorHex,
                    "friendIds" to newMember.friendIds,
                    "creatorId" to current.id
                )
                firestore.collection("users").document(newMember.id).set(map).await()

                val updatedCurrentFriendIds = (current.friendIds + newMember.id).distinct()
                firestore.collection("users").document(current.id).update("friendIds", updatedCurrentFriendIds).await()

                val updatedCurrent = current.copy(friendIds = updatedCurrentFriendIds)
                _currentUser.value = updatedCurrent
                _members.value = _members.value.map { if (it.id == current.id) updatedCurrent else it } + newMember

                AddFriendResult.Success(newMember, isNewUser = true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add friend by email", e)
            AddFriendResult.Error(e.localizedMessage ?: "Failed to add friend")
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
        val splitMaps = splits.map {
            hashMapOf("memberId" to it.memberId, "amount" to it.amount)
        }
        val participantIds = (splits.map { it.memberId } + paidById).distinct()
        val map = hashMapOf(
            "id" to newExpense.id,
            "groupId" to (groupId ?: ""),
            "title" to newExpense.title,
            "totalAmount" to newExpense.totalAmount,
            "paidById" to newExpense.paidById,
            "splits" to splitMaps,
            "participantIds" to participantIds,
            "category" to newExpense.category.name,
            "timestamp" to newExpense.timestamp,
            "notes" to newExpense.notes
        )
        firestore.collection("expenses").document(newExpense.id).set(map).await()
        newExpense
    }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> = runCatching {
        firestore.collection("expenses").document(expenseId).delete().await()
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
        val participantIds = listOf(fromMemberId, toMemberId).distinct()
        val map = hashMapOf(
            "id" to newSettlement.id,
            "groupId" to (groupId ?: ""),
            "fromMemberId" to newSettlement.fromMemberId,
            "toMemberId" to newSettlement.toMemberId,
            "participantIds" to participantIds,
            "amount" to newSettlement.amount,
            "timestamp" to newSettlement.timestamp
        )
        firestore.collection("settlements").document(newSettlement.id).set(map).await()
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
