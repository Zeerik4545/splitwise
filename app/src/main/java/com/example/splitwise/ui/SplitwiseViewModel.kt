package com.example.splitwise.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.LedgerRepository
import com.example.splitwise.data.SplitwiseRepository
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
    private val authenticationRepository: AuthenticationRepository,
    private val ledgerRepository: LedgerRepository,
    private val ledgerCalculator: LedgerCalculator = LedgerCalculator()
) : ViewModel() {

    constructor(
        repository: SplitwiseRepository,
        ledgerCalculator: LedgerCalculator = LedgerCalculator()
    ) : this(repository, repository, ledgerCalculator)

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId

    private val _selectedFriendId = MutableStateFlow<String?>(null)
    val selectedFriendId: StateFlow<String?> = _selectedFriendId

    private val repoState = combine(
        authenticationRepository.currentUser,
        ledgerRepository.members,
        ledgerRepository.groups,
        ledgerRepository.expenses,
        ledgerRepository.settlements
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
                val groupSettlements = repo.settlements.filter { it.groupId == group.id }
                val totalSpend = groupExpenses.sumOf { it.totalAmount }
                val balances = ledgerCalculator.calculateBalances(
                    memberIds = group.memberIds,
                    expenses = groupExpenses,
                    settlements = groupSettlements,
                    groupId = group.id
                )
                val userBal = balances[currentUserId] ?: 0.0

                GroupUiModel(
                    group = group,
                    members = group.memberIds.mapNotNull { memberMap[it] },
                    userBalance = userBal,
                    totalSpend = CurrencyUtils.toDecimal(groupExpenses.sumOf { CurrencyUtils.toCents(it.totalAmount) })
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
                        balanceWithUser = ledgerCalculator.calculateDirectBalance(
                            currentUserId = currentUserId,
                            friendId = friend.id,
                            expenses = repo.expenses,
                            settlements = repo.settlements
                        )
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

            val allBalances = ledgerCalculator.calculateBalances(
                memberIds = allowedMemberIds,
                expenses = userExpenses,
                settlements = userSettlements
            )
            val userNetBalance = allBalances[currentUserId] ?: 0.0
            val simplifiedDebts = ledgerCalculator.calculateSimplifiedDebts(
                memberIds = allowedMemberIds,
                expenses = userExpenses,
                settlements = userSettlements
            )
                .filter { it.fromMemberId == currentUserId || it.toMemberId == currentUserId }

            var totalYouAreOwedCents = 0L
            var totalYouOweCents = 0L

            for (debt in simplifiedDebts) {
                val debtCents = CurrencyUtils.toCents(debt.amount)
                if (debt.toMemberId == currentUserId) {
                    totalYouAreOwedCents += debtCents
                } else if (debt.fromMemberId == currentUserId) {
                    totalYouOweCents += debtCents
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
                    netBalance = userNetBalance,
                    totalYouAreOwed = CurrencyUtils.toDecimal(totalYouAreOwedCents),
                    totalYouOwe = CurrencyUtils.toDecimal(totalYouOweCents)
                ),
                selectedGroupId = selectedGroupId,
                selectedFriendId = selectedFriendId
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SplitwiseUiState(currentUser = authenticationRepository.currentUser.value)
    )

    suspend fun signUp(name: String, email: String, password: String): com.example.splitwise.data.AuthResult {
        return authenticationRepository.signUp(name, email, password)
    }

    suspend fun signIn(email: String, password: String): com.example.splitwise.data.AuthResult {
        return authenticationRepository.signIn(email, password)
    }

    fun signOut() {
        _selectedGroupId.value = null
        _selectedFriendId.value = null
        authenticationRepository.signOut()
    }

    fun selectGroup(groupId: String?) {
        _selectedGroupId.value = groupId
    }

    fun selectFriend(friendId: String?) {
        _selectedFriendId.value = friendId
    }

    suspend fun addGroup(name: String, category: GroupCategory, memberIds: List<String>): Result<Group> {
        return ledgerRepository.addGroup(name, category, memberIds)
    }

    suspend fun addMember(name: String, email: String = ""): Result<Member> {
        return ledgerRepository.addMember(name, email)
    }

    suspend fun addExpense(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String? = null,
        notes: String = ""
    ): Result<Expense> {
        return ledgerRepository.addExpense(title, amount, paidById, splits, category, groupId, notes)
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        return ledgerRepository.deleteExpense(expenseId)
    }

    suspend fun settleUp(fromMemberId: String, toMemberId: String, amount: Double, groupId: String? = null): Result<Settlement> {
        return ledgerRepository.addSettlement(fromMemberId, toMemberId, amount, groupId)
    }

    suspend fun addFriendByEmail(email: String, nameIfNew: String = ""): com.example.splitwise.data.AddFriendResult {
        return ledgerRepository.addFriendByEmail(email, nameIfNew)
    }

    fun getGroupBalances(groupId: String): Map<String, Double> {
        val group = ledgerRepository.groups.value.firstOrNull { it.id == groupId } ?: return emptyMap()
        return ledgerCalculator.calculateBalances(
            memberIds = group.memberIds,
            expenses = ledgerRepository.expenses.value.filter { it.groupId == groupId },
            settlements = ledgerRepository.settlements.value.filter { it.groupId == groupId },
            groupId = groupId
        )
    }

    fun getGroupDebts(groupId: String): List<Debt> {
        val group = ledgerRepository.groups.value.firstOrNull { it.id == groupId } ?: return emptyList()
        return ledgerCalculator.calculateSimplifiedDebts(
            memberIds = group.memberIds,
            expenses = ledgerRepository.expenses.value.filter { it.groupId == groupId },
            settlements = ledgerRepository.settlements.value.filter { it.groupId == groupId },
            groupId = groupId
        )
    }

    fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        return ledgerRepository.getSharedExpensesWithFriend(friendId)
    }

    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        return ledgerRepository.getSharedSettlementsWithFriend(friendId)
    }

    fun getFriendBalance(friendId: String): Double {
        val currentUserId = authenticationRepository.currentUser.value?.id ?: return 0.0
        return ledgerCalculator.calculateDirectBalance(
            currentUserId = currentUserId,
            friendId = friendId,
            expenses = ledgerRepository.expenses.value,
            settlements = ledgerRepository.settlements.value
        )
    }
}
