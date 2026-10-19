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
import com.example.splitwise.SplitwiseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.min
import kotlin.math.round

class FirestoreSplitwiseRepository : SplitwiseRepository {

    private val TAG = "FirestoreSplitwise"
    private val firestore = FirebaseFirestore.getInstance()

    private val prefs by lazy {
        try {
            SplitwiseApp.appContext.getSharedPreferences("splitwise_prefs", android.content.Context.MODE_PRIVATE)
        } catch (e: Exception) {
            null
        }
    }

    private fun getSavedUserId(): String? = prefs?.getString("current_user_id", null)

    private fun saveUserId(userId: String?) {
        try {
            prefs?.edit()?.apply {
                if (userId != null) putString("current_user_id", userId)
                else remove("current_user_id")
                apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving user id", e)
        }
    }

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

    private var membersListener: ListenerRegistration? = null
    private var groupsListener: ListenerRegistration? = null
    private var expensesListener: ListenerRegistration? = null
    private var settlementsListener: ListenerRegistration? = null

    init {
        listenToFirestoreRealtime()
    }

    private fun listenToFirestoreRealtime() {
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
                        val isCurrent = _currentUser.value?.id == id
                        Member(id = id, name = name, email = email, avatarColorHex = color, isCurrentUser = isCurrent, friendIds = friendIds)
                    } catch (e: Exception) {
                        null
                    }
                }
                _members.value = list

                // Resolve current user based on device preference
                val savedId = getSavedUserId()
                if (savedId != null) {
                    val found = list.find { it.id == savedId }
                    if (found != null) {
                        _currentUser.value = found.copy(isCurrentUser = true)
                    }
                } else if (_currentUser.value != null) {
                    val updatedCurrent = list.find { it.id == _currentUser.value?.id }
                    if (updatedCurrent != null) {
                        _currentUser.value = updatedCurrent.copy(isCurrentUser = true)
                    }
                }
            }
        }

        // 2. Groups
        groupsListener = firestore.collection("groups").addSnapshotListener { snapshot, error ->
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

        // 3. Expenses
        expensesListener = firestore.collection("expenses").addSnapshotListener { snapshot, error ->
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

        // 4. Settlements
        settlementsListener = firestore.collection("settlements").addSnapshotListener { snapshot, error ->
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

    override fun signUp(name: String, email: String): Member {
        val cleanEmail = email.trim().lowercase()
        val existing = _members.value.find { it.email.trim().lowercase() == cleanEmail }
        if (existing != null) {
            val updated = existing.copy(
                name = if (name.isNotBlank()) name.trim() else existing.name,
                isCurrentUser = true
            )
            if (name.isNotBlank() && name.trim() != existing.name) {
                firestore.collection("users").document(existing.id).update("name", name.trim())
            }
            saveUserId(existing.id)
            _currentUser.value = updated
            return updated
        }

        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF3F51B5)
        val newMember = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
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
            "friendIds" to newMember.friendIds
        )
        firestore.collection("users").document(newMember.id).set(map)
        saveUserId(newMember.id)
        _currentUser.value = newMember
        return newMember
    }

    override fun signIn(email: String): Boolean {
        val cleanEmail = email.trim().lowercase()
        val existing = _members.value.find { it.email.trim().lowercase() == cleanEmail }
        return if (existing != null) {
            saveUserId(existing.id)
            _currentUser.value = existing.copy(isCurrentUser = true)
            true
        } else {
            false
        }
    }

    override fun signOut() {
        saveUserId(null)
        _currentUser.value = null
    }

    override fun switchUser(memberId: String): Boolean {
        val found = _members.value.find { it.id == memberId }
        return if (found != null) {
            saveUserId(found.id)
            _currentUser.value = found.copy(isCurrentUser = true)
            true
        } else {
            false
        }
    }

    override fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Group {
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
        firestore.collection("groups").document(newGroup.id).set(map)
        return newGroup
    }

    override fun addMember(name: String, email: String): Member {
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
            "friendIds" to newMember.friendIds
        )
        firestore.collection("users").document(newMember.id).set(map)
        if (current != null) {
            val updatedFriendIds = (current.friendIds + newMember.id).distinct()
            firestore.collection("users").document(current.id).update("friendIds", updatedFriendIds)
            _currentUser.value = current.copy(friendIds = updatedFriendIds)
        }
        return newMember
    }

    override fun addFriendByEmail(email: String, nameIfNew: String): AddFriendResult {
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
                val updatedCurrentFriendIds = (current.friendIds + existing.id).distinct()
                val updatedFriendFriendIds = (existing.friendIds + current.id).distinct()

                firestore.collection("users").document(current.id).update("friendIds", updatedCurrentFriendIds)
                firestore.collection("users").document(existing.id).update("friendIds", updatedFriendFriendIds)

                val updatedCurrent = current.copy(friendIds = updatedCurrentFriendIds)
                val updatedFriend = existing.copy(friendIds = updatedFriendFriendIds)
                _currentUser.value = updatedCurrent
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
            val map = hashMapOf(
                "id" to newMember.id,
                "name" to newMember.name,
                "email" to newMember.email,
                "avatarColorHex" to newMember.avatarColorHex,
                "friendIds" to newMember.friendIds
            )
            firestore.collection("users").document(newMember.id).set(map)

            val updatedCurrentFriendIds = (current.friendIds + newMember.id).distinct()
            firestore.collection("users").document(current.id).update("friendIds", updatedCurrentFriendIds)

            val updatedCurrent = current.copy(friendIds = updatedCurrentFriendIds)
            _currentUser.value = updatedCurrent
            _members.value = _members.value.map { if (it.id == current.id) updatedCurrent else it } + newMember

            AddFriendResult.Success(newMember, isNewUser = true)
        }
    }

    override fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String?,
        notes: String
    ): Expense {
        val newExpense = Expense(
            id = "exp_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            title = title,
            totalAmount = round(amount * 100.0) / 100.0,
            paidById = paidById,
            splits = splits,
            category = category,
            timestamp = System.currentTimeMillis(),
            notes = notes
        )
        val splitMaps = splits.map {
            hashMapOf("memberId" to it.memberId, "amount" to it.amount)
        }
        val map = hashMapOf(
            "id" to newExpense.id,
            "groupId" to (groupId ?: ""),
            "title" to newExpense.title,
            "totalAmount" to newExpense.totalAmount,
            "paidById" to newExpense.paidById,
            "splits" to splitMaps,
            "category" to newExpense.category.name,
            "timestamp" to newExpense.timestamp,
            "notes" to newExpense.notes
        )
        firestore.collection("expenses").document(newExpense.id).set(map)
        return newExpense
    }

    override fun deleteExpense(expenseId: String) {
        firestore.collection("expenses").document(expenseId).delete()
    }

    override fun addSettlement(
        fromMemberId: String,
        toMemberId: String,
        amount: Double,
        groupId: String?
    ): Settlement {
        val newSettlement = Settlement(
            id = "settle_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            fromMemberId = fromMemberId,
            toMemberId = toMemberId,
            amount = round(amount * 100.0) / 100.0,
            timestamp = System.currentTimeMillis()
        )
        val map = hashMapOf(
            "id" to newSettlement.id,
            "groupId" to (groupId ?: ""),
            "fromMemberId" to newSettlement.fromMemberId,
            "toMemberId" to newSettlement.toMemberId,
            "amount" to newSettlement.amount,
            "timestamp" to newSettlement.timestamp
        )
        firestore.collection("settlements").document(newSettlement.id).set(map)
        return newSettlement
    }

    override fun getMember(id: String): Member? {
        return _members.value.find { it.id == id }
    }

    override fun getGroup(id: String): Group? {
        return _groups.value.find { it.id == id }
    }

    override fun calculateBalances(groupId: String?): Map<String, Double> {
        val balances = mutableMapOf<String, Double>()
        _members.value.forEach { balances[it.id] = 0.0 }

        val filteredExpenses = if (groupId != null) {
            _expenses.value.filter { it.groupId == groupId }
        } else {
            _expenses.value
        }

        for (expense in filteredExpenses) {
            val payerCurrent = balances.getOrDefault(expense.paidById, 0.0)
            balances[expense.paidById] = payerCurrent + expense.totalAmount

            for (split in expense.splits) {
                val current = balances.getOrDefault(split.memberId, 0.0)
                balances[split.memberId] = current - split.amount
            }
        }

        val filteredSettlements = if (groupId != null) {
            _settlements.value.filter { it.groupId == groupId }
        } else {
            _settlements.value
        }

        for (settlement in filteredSettlements) {
            val fromBalance = balances.getOrDefault(settlement.fromMemberId, 0.0)
            balances[settlement.fromMemberId] = fromBalance + settlement.amount

            val toBalance = balances.getOrDefault(settlement.toMemberId, 0.0)
            balances[settlement.toMemberId] = toBalance - settlement.amount
        }

        return balances.mapValues { round(it.value * 100.0) / 100.0 }
    }

    override fun calculateSimplifiedDebts(groupId: String?): List<Debt> {
        val balances = calculateBalances(groupId)

        data class BalanceItem(val memberId: String, var amount: Double)

        val debtors = mutableListOf<BalanceItem>()
        val creditors = mutableListOf<BalanceItem>()

        for ((memberId, net) in balances) {
            if (net < -0.01) {
                debtors.add(BalanceItem(memberId, -net))
            } else if (net > 0.01) {
                creditors.add(BalanceItem(memberId, net))
            }
        }

        debtors.sortByDescending { it.amount }
        creditors.sortByDescending { it.amount }

        val simplifiedDebts = mutableListOf<Debt>()

        var debtorIndex = 0
        var creditorIndex = 0

        while (debtorIndex < debtors.size && creditorIndex < creditors.size) {
            val debtor = debtors[debtorIndex]
            val creditor = creditors[creditorIndex]

            val settleAmount = min(debtor.amount, creditor.amount)
            if (settleAmount > 0.01) {
                simplifiedDebts.add(
                    Debt(
                        fromMemberId = debtor.memberId,
                        toMemberId = creditor.memberId,
                        amount = round(settleAmount * 100.0) / 100.0,
                        groupId = groupId
                    )
                )
            }

            debtor.amount -= settleAmount
            creditor.amount -= settleAmount

            if (debtor.amount < 0.01) {
                debtorIndex++
            }
            if (creditor.amount < 0.01) {
                creditorIndex++
            }
        }

        return simplifiedDebts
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
        var balance = 0.0

        for (expense in _expenses.value) {
            val userSplit = expense.splits.find { it.memberId == currentUserId }?.amount ?: 0.0
            val friendSplit = expense.splits.find { it.memberId == friendId }?.amount ?: 0.0

            if (expense.paidById == currentUserId && friendSplit > 0.0) {
                balance += friendSplit
            } else if (expense.paidById == friendId && userSplit > 0.0) {
                balance -= userSplit
            }
        }

        for (s in _settlements.value) {
            if (s.fromMemberId == friendId && s.toMemberId == currentUserId) {
                balance -= s.amount
            } else if (s.fromMemberId == currentUserId && s.toMemberId == friendId) {
                balance += s.amount
            }
        }

        return round(balance * 100.0) / 100.0
    }
}
