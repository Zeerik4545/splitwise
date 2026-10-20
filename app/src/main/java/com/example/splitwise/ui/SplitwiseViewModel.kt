package com.example.splitwise.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.LedgerRepository
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.LedgerCalculator
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** [userBalance] and [totalSpend] are in the group's currency. */
data class GroupUiModel(
    val group: Group,
    val members: List<Member>,
    val userBalance: Money,
    val totalSpend: Money
)

/** [balancesWithUser]: one non-zero amount per currency; positive = the friend owes the user. */
data class FriendUiModel(
    val member: Member,
    val balancesWithUser: List<Money>
)

/** The signed-in user's position in one currency. Currencies are never converted or summed together. */
data class CurrencySummary(
    val net: Money,
    val youAreOwed: Money,
    val youOwe: Money
)

data class SplitwiseUiState(
    val currentUser: Member?,
    val members: List<Member> = emptyList(),
    val friends: List<FriendUiModel> = emptyList(),
    val groups: List<GroupUiModel> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val allSettlements: List<Settlement> = emptyList(),
    val overallDebts: List<Debt> = emptyList(),
    /** One entry per currency the user has activity in, ordered by currency code. */
    val summaries: List<CurrencySummary> = emptyList(),
    /** False until the first state is computed from the repositories, so screens show loading, not empty or "no access". */
    val isLoaded: Boolean = false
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

    /** Health of the realtime ledger listeners; screens pick loading / offline / failed views from it. */
    val syncState: StateFlow<SyncState> = ledgerRepository.syncState

    fun retrySync() = ledgerRepository.retrySync()

    private val repoState = combine(
        authenticationRepository.currentUser,
        ledgerRepository.members,
        ledgerRepository.groups,
        ledgerRepository.expenses,
        ledgerRepository.settlements
    ) { currentUser, members, groups, expenses, settlements ->
        RepoState(currentUser, members, groups, expenses, settlements)
    }

    val uiState: StateFlow<SplitwiseUiState> = repoState.map { repo ->
        val currentUser = repo.currentUser
        if (currentUser == null) {
            SplitwiseUiState(
                currentUser = null,
                members = emptyList(),
                isLoaded = true
            )
        } else {
            val memberMap = repo.members.associateBy { it.id }
            val currentUserId = currentUser.id

            // Multi-tenant: Only include groups where currentUser is a member
            val userGroups = repo.groups.filter { it.memberIds.contains(currentUserId) }
            val userGroupIds = userGroups.map { it.id }.toSet()

            val groupUiModels = userGroups.map { group ->
                // A group's ledger is in its own currency; anything else is invalid data and left out.
                val zero = Money.zero(group.currency)
                val groupExpenses = repo.expenses.filter { it.groupId == group.id && it.total.currency == group.currency }
                val groupSettlements = repo.settlements.filter { it.groupId == group.id && it.amount.currency == group.currency }
                GroupUiModel(
                    group = group,
                    members = group.memberIds.mapNotNull { memberMap[it] },
                    userBalance = ledgerCalculator.balances(groupExpenses, groupSettlements)[group.currency]?.get(currentUserId) ?: zero,
                    totalSpend = groupExpenses.fold(zero) { sum, e -> sum + e.total }
                )
            }

            // Multi-tenant: Friends are users in friendIds, or who added current user, or direct 1-on-1 expense partners
            val directFriendIdsFromExpenses = repo.expenses
                .filter { it.groupId == null && currentUserId in it.participantIds }
                .flatMap { it.participantIds }

            val friendIdsSet = (
                currentUser.friendIds +
                repo.members.filter { it.friendIds.contains(currentUserId) }.map { it.id } +
                directFriendIdsFromExpenses
            ).filter { it != currentUserId }.distinct().toSet()

            val friendUiModels = friendIdsSet.mapNotNull { friendId ->
                memberMap[friendId]?.let { friend ->
                    FriendUiModel(
                        member = friend,
                        balancesWithUser = ledgerCalculator.directBalance(currentUserId, friend.id, repo.expenses, repo.settlements)
                    )
                }
            }

            // Multi-tenant: Only include expenses belonging to user groups or directly involving user
            val userExpenses = repo.expenses.filter { exp ->
                (exp.groupId != null && userGroupIds.contains(exp.groupId)) || currentUserId in exp.participantIds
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

            val simplifiedDebts = ledgerCalculator.simplifiedDebts(userExpenses, userSettlements)
                .filter { it.fromMemberId == currentUserId || it.toMemberId == currentUserId }

            val summaries = ledgerCalculator.balances(userExpenses, userSettlements).mapNotNull { (currency, ledger) ->
                val net = ledger[currentUserId] ?: return@mapNotNull null
                val inCurrency = simplifiedDebts.filter { it.amount.currency == currency }
                val zero = Money.zero(currency)
                CurrencySummary(
                    net = net,
                    youAreOwed = inCurrency.filter { it.toMemberId == currentUserId }.fold(zero) { sum, d -> sum + d.amount },
                    youOwe = inCurrency.filter { it.fromMemberId == currentUserId }.fold(zero) { sum, d -> sum + d.amount }
                )
            }

            SplitwiseUiState(
                currentUser = currentUser,
                members = visibleMembers,
                friends = friendUiModels,
                groups = groupUiModels,
                allExpenses = userExpenses,
                allSettlements = userSettlements,
                overallDebts = simplifiedDebts,
                summaries = summaries,
                isLoaded = true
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
        authenticationRepository.signOut()
    }

    suspend fun addGroup(group: Group): Result<Group> = ledgerRepository.addGroup(group)

    suspend fun addMember(name: String, email: String = ""): Result<Member> {
        return ledgerRepository.addMember(name, email)
    }

    suspend fun addExpense(expense: Expense): Result<Expense> = ledgerRepository.addExpense(expense)

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        return ledgerRepository.deleteExpense(expenseId)
    }

    suspend fun settleUp(settlement: Settlement): Result<Settlement> = ledgerRepository.addSettlement(settlement)

    suspend fun addFriendByEmail(email: String, nameIfNew: String = ""): com.example.splitwise.data.AddFriendResult {
        return ledgerRepository.addFriendByEmail(email, nameIfNew)
    }

    /** Net balance per member of [groupId], in the group's currency. */
    fun getGroupBalances(groupId: String): Map<String, Money> {
        val group = ledgerRepository.groups.value.firstOrNull { it.id == groupId } ?: return emptyMap()
        return ledgerCalculator.balances(
            ledgerRepository.expenses.value.filter { it.groupId == groupId },
            ledgerRepository.settlements.value.filter { it.groupId == groupId }
        )[group.currency].orEmpty()
    }

    fun getGroupDebts(groupId: String): List<Debt> = ledgerCalculator.simplifiedDebts(
        ledgerRepository.expenses.value.filter { it.groupId == groupId },
        ledgerRepository.settlements.value.filter { it.groupId == groupId },
        groupId
    )

    fun getSharedExpensesWithFriend(friendId: String): List<Expense> {
        return ledgerRepository.getSharedExpensesWithFriend(friendId)
    }

    fun getSharedSettlementsWithFriend(friendId: String): List<Settlement> {
        return ledgerRepository.getSharedSettlementsWithFriend(friendId)
    }

    /** Direct balance with [friendId], one non-zero amount per currency; positive = the friend owes the user. */
    fun getFriendBalance(friendId: String): List<Money> {
        val currentUserId = authenticationRepository.currentUser.value?.id ?: return emptyList()
        return ledgerCalculator.directBalance(
            currentUserId = currentUserId,
            friendId = friendId,
            expenses = ledgerRepository.expenses.value,
            settlements = ledgerRepository.settlements.value
        )
    }
}
