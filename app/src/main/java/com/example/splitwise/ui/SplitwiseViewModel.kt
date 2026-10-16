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
import kotlin.math.abs
import kotlin.math.round

data class GroupUiModel(
    val group: Group,
    val members: List<Member>,
    val userBalance: Double,
    val totalSpend: Double
)

data class UserSummary(
    val netBalance: Double,
    val totalYouAreOwed: Double,
    val totalYouOwe: Double
)

data class SplitwiseUiState(
    val currentUser: Member,
    val members: List<Member> = emptyList(),
    val groups: List<GroupUiModel> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val allSettlements: List<Settlement> = emptyList(),
    val overallDebts: List<Debt> = emptyList(),
    val summary: UserSummary = UserSummary(0.0, 0.0, 0.0),
    val selectedGroupId: String? = null
)

class SplitwiseViewModel(
    private val repository: SplitwiseRepository
) : ViewModel() {

    private val _selectedGroupId = MutableStateFlow<String?>(null)
    val selectedGroupId: StateFlow<String?> = _selectedGroupId

    val uiState: StateFlow<SplitwiseUiState> = combine(
        repository.members,
        repository.groups,
        repository.expenses,
        repository.settlements,
        _selectedGroupId
    ) { members, groups, expenses, settlements, selectedGroupId ->
        val memberMap = members.associateBy { it.id }
        val currentUserId = repository.currentUser.id

        val groupUiModels = groups.map { group ->
            val groupExpenses = expenses.filter { it.groupId == group.id }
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

        val allBalances = repository.calculateBalances(null)
        val userNetBalance = allBalances[currentUserId] ?: 0.0

        val simplifiedDebts = repository.calculateSimplifiedDebts(null)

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
            currentUser = repository.currentUser,
            members = members,
            groups = groupUiModels,
            allExpenses = expenses,
            allSettlements = settlements,
            overallDebts = simplifiedDebts,
            summary = UserSummary(
                netBalance = round(userNetBalance * 100.0) / 100.0,
                totalYouAreOwed = round(totalYouAreOwed * 100.0) / 100.0,
                totalYouOwe = round(totalYouOwe * 100.0) / 100.0
            ),
            selectedGroupId = selectedGroupId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SplitwiseUiState(currentUser = repository.currentUser)
    )

    fun selectGroup(groupId: String?) {
        _selectedGroupId.value = groupId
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
}
