package com.example.splitwise.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.math.round

data class GroupUiModel(
    val group: Group,
    val members: List<Member>,
    val userBalance: Double,
    val totalSpend: Double
)

data class FriendUiModel(
    val member: Member,
    val balanceWithUser: Double
)

data class UserSummary(
    val netBalance: Double,
    val totalYouAreOwed: Double,
    val totalYouOwe: Double
)

data class SplitwiseUiState(
    val currentUser: Member?,
    val members: List<Member> = emptyList(),
    val friends: List<FriendUiModel> = emptyList(),
    val groups: List<GroupUiModel> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val allSettlements: List<Settlement> = emptyList(),
    val overallDebts: List<Debt> = emptyList(),
    val summary: UserSummary = UserSummary(0.0, 0.0, 0.0),
    val selectedGroupId: String? = null,
    val selectedFriendId: String? = null
)

private data class RepoState(
    val currentUser: Member?,
    val members: List<Member>,
    val groups: List<Group>,
    val expenses: List<Expense>,
    val settlements: List<Settlement>
)

class SplitwiseViewModel(
    private val repository: SplitwiseRepository
) : ViewModel() {

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId

    private val _selectedFriendId = MutableStateFlow<String?>(null)
    val selectedFriendId: StateFlow<String?> = _selectedFriendId

    private val repoState = combine(
        repository.currentUser,
        repository.members,
        repository.groups,
        repository.expenses,
        repository.settlements
    ) { currentUser, members, groups, expenses, settlements ->
        RepoState(currentUser, members, groups, expenses, settlements)
    }

    val uiState: StateFlow<SplitwiseUiState> = combine(
        repoState,
        _selectedGroupId,
        _selectedFriendId
    ) { repo, selectedGroupId, selectedFriendId ->
        val currentUser = repo.currentUser
        if (currentUser == null) {
            SplitwiseUiState(
                currentUser = null,
                members = emptyList()
            )
        } else {
            val memberMap = repo.members.associateBy { it.id }
            val currentUserId = currentUser.id

            // Multi-tenant: Only include groups where currentUser is a member
            val userGroups = repo.groups.filter { it.memberIds.contains(currentUserId) }
            val userGroupIds = userGroups.map { it.id }.toSet()

            val groupUiModels = userGroups.map { group ->
                val groupExpenses = repo.expenses.filter { it.groupId == group.id }
                val totalSpend = groupExpenses.sumOf { it.totalAmount }
                val balances = repository.calculateBalances(group.id)
                val userBal = balances[currentUserId] ?: 0.0

                GroupUiModel(
                    group = group,
                    members = group.memberIds.mapNotNull { memberMap[it] },
                    userBalance = userBal,
                    totalSpend = round(totalSpend * 100.0) / 100.0
                )
            }

            // Multi-tenant: Friends are users in friendIds, or who added current user, or direct 1-on-1 expense partners
            val directFriendIdsFromExpenses = repo.expenses
                .filter { (it.groupId == null || it.groupId.isEmpty()) && (it.paidById == currentUserId || it.splits.any { s -> s.memberId == currentUserId }) }
                .flatMap { it.splits.map { s -> s.memberId } + it.paidById }
                .filter { it != currentUserId }

            val friendIdsSet = (
                currentUser.friendIds +
                repo.members.filter { it.friendIds.contains(currentUserId) }.map { it.id } +
                directFriendIdsFromExpenses
            ).filter { it != currentUserId }.distinct().toSet()

            val friendUiModels = friendIdsSet.mapNotNull { friendId ->
                memberMap[friendId]?.let { friend ->
                    FriendUiModel(
                        member = friend,
                        balanceWithUser = repository.getFriendDirectBalance(friend.id)
                    )
                }
            }

            // Multi-tenant: Only include expenses belonging to user groups or directly involving user
            val userExpenses = repo.expenses.filter { exp ->
                (exp.groupId != null && userGroupIds.contains(exp.groupId)) ||
                exp.paidById == currentUserId ||
                exp.splits.any { it.memberId == currentUserId }
            }

            // Multi-tenant: Only include settlements in user groups or involving user
            val userSettlements = repo.settlements.filter { s ->
                (s.groupId != null && userGroupIds.contains(s.groupId)) ||
                s.fromMemberId == currentUserId ||
                s.toMemberId == currentUserId
            }

            // Multi-tenant: Allowed members for UI dropdowns/dialogs (user + friends + co-members in groups)
            val allowedMemberIds = (friendIdsSet + userGroups.flatMap { it.memberIds } + currentUserId).distinct()
            val visibleMembers = allowedMemberIds.mapNotNull { memberMap[it] }

            val allBalances = repository.calculateBalances(null)
            val userNetBalance = allBalances[currentUserId] ?: 0.0
            val simplifiedDebts = repository.calculateSimplifiedDebts(null)
                .filter { it.fromMemberId == currentUserId || it.toMemberId == currentUserId }

            var totalYouAreOwed = 0.0
            var totalYouOwe = 0.0

            for (debt in simplifiedDebts) {
                if (debt.toMemberId == currentUserId) {
                    totalYouAreOwed += debt.amount
                } else if (debt.fromMemberId == currentUserId) {
                    totalYouOwe += debt.amount
                }
            }

            SplitwiseUiState(
                currentUser = currentUser,
                members = visibleMembers,
                friends = friendUiModels,
                groups = groupUiModels,
                allExpenses = userExpenses,
                allSettlements = userSettlements,
                overallDebts = simplifiedDebts,
                summary = UserSummary(
                    netBalance = round(userNetBalance * 100.0) / 100.0,
                    totalYouAreOwed = round(totalYouAreOwed * 100.0) / 100.0,
                    totalYouOwe = round(totalYouOwe * 100.0) / 100.0
                ),
                selectedGroupId = selectedGroupId,
                selectedFriendId = selectedFriendId
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SplitwiseUiState(currentUser = repository.currentUser.value)
    )

    fun signUp(name: String, email: String): Member {
        return repository.signUp(name, email)
    }

    fun signIn(email: String): Boolean {
        return repository.signIn(email)
    }

    fun addFriendByEmail(email: String, nameIfNew: String = ""): com.example.splitwise.data.AddFriendResult {
        return repository.addFriendByEmail(email, nameIfNew)
    }

    fun signOut() {
        _selectedGroupId.value = null
        _selectedFriendId.value = null
        repository.signOut()
    }

    fun switchUser(memberId: String): Boolean {
        _selectedGroupId.value = null
        _selectedFriendId.value = null
        return repository.switchUser(memberId)
    }

    fun selectGroup(groupId: String?) {
        _selectedGroupId.value = groupId
    }

    fun selectFriend(friendId: String?) {
        _selectedFriendId.value = friendId
    }

    fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Group {
        return repository.addGroup(name, category, memberIds)
    }

    fun addMember(name: String, email: String = ""): Member {
        return repository.addMember(name, email)
    }

    fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String? = null,
        notes: String = ""
    ): Expense {
        return repository.addExpense(title, amount, paidById, splits, category, groupId, notes)
    }

    fun deleteExpense(expenseId: String) {
        repository.deleteExpense(expenseId)
    }

    fun settleUp(fromMemberId: String, toMemberId: String, amount: Double, groupId: String? = null) {
        repository.addSettlement(fromMemberId, toMemberId, amount, groupId)
    }

    fun getGroupBalances(groupId: String): Map<String, Double> {
        return repository.calculateBalances(groupId)
    }

    fun getGroupDebts(groupId: String): List<Debt> {
        return repository.calculateSimplifiedDebts(groupId)
    }

    fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        return repository.getSharedExpensesWithFriend(friendId)
    }

    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        return repository.getSharedSettlementsWithFriend(friendId)
    }

    fun getFriendBalance(friendId: String): Double {
        return repository.getFriendDirectBalance(friendId)
    }
}
