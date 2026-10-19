package com.example.splitwise.data

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.round

sealed class AddFriendResult {
    data class Success(val friend: Member, val isNewUser: Boolean) : AddFriendResult()
    data class AlreadyFriends(val friend: Member) : AddFriendResult()
    object CannotAddSelf : AddFriendResult()
    object InvalidEmail : AddFriendResult()
    data class Error(val message: String) : AddFriendResult()
}

interface SplitwiseRepository {
    val members: StateFlow<List<Member>>
    val groups: StateFlow<List<Group>>
    val expenses: StateFlow<List<Expense>>
    val settlements: StateFlow<List<Settlement>>

    val currentUser: StateFlow<Member?>

    fun signUp(name: String, email: String): Member
    fun signIn(email: String): Boolean
    fun signOut()
    fun switchUser(memberId: String): Boolean

    fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Group
    fun addMember(name: String, email: String = ""): Member
    fun addFriendByEmail(email: String, nameIfNew: String = ""): AddFriendResult
    fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String? = null,
        notes: String = ""
    ): Expense
    fun deleteExpense(expenseId: String)
    fun addSettlement(fromMemberId: String, toMemberId: String, amount: Double, groupId: String? = null): Settlement

    fun getMember(id: String): Member?
    fun getGroup(id: String): Group?
    fun calculateBalances(groupId: String? = null): Map<String, Double>
    fun calculateSimplifiedDebts(groupId: String? = null): List<Debt>
    fun getSharedExpensesWithFriend(friendId: String): List<Expense>
    fun getFriendDirectBalance(friendId: String): Double
    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement>
}

class DefaultSplitwiseRepository : SplitwiseRepository {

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

    override fun signUp(name: String, email: String): Member {
        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722, 0xFF3F51B5)
        val newMember = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = name,
            email = email,
            avatarColorHex = colors.random(),
            isCurrentUser = true
        )
        _members.value = _members.value + newMember
        _currentUser.value = newMember
        return newMember
    }

    override fun signIn(email: String): Boolean {
        val existing = _members.value.find { it.email.equals(email.trim(), ignoreCase = true) }
        return if (existing != null) {
            _currentUser.value = existing.copy(isCurrentUser = true)
            true
        } else {
            false
        }
    }

    override fun signOut() {
        _currentUser.value = null
    }

    override fun switchUser(memberId: String): Boolean {
        val found = _members.value.find { it.id == memberId }
        return if (found != null) {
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
        _groups.value = listOf(newGroup) + _groups.value
        return newGroup
    }

    override fun addMember(name: String, email: String): Member {
        val colors = listOf(0xFF009688, 0xFF4CAF50, 0xFF00BCD4, 0xFF673AB7, 0xFFE91E63, 0xFFFF5722)
        val newMember = Member(
            id = "user_" + UUID.randomUUID().toString().take(8),
            name = name,
            email = email,
            avatarColorHex = colors.random()
        )
        _members.value = _members.value + newMember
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
                val updatedCurrent = current.copy(friendIds = (current.friendIds + existing.id).distinct())
                val updatedFriend = existing.copy(friendIds = (existing.friendIds + current.id).distinct())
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
            val updatedCurrent = current.copy(friendIds = (current.friendIds + newMember.id).distinct())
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
        _expenses.value = listOf(newExpense) + _expenses.value
        return newExpense
    }

    override fun deleteExpense(expenseId: String) {
        _expenses.value = _expenses.value.filterNot { it.id == expenseId }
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
        _settlements.value = listOf(newSettlement) + _settlements.value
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
