package com.example.splitwise.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.splitwise.data.AccountDeletionResult
import com.example.splitwise.data.AuthenticationRepository
import com.example.splitwise.data.JoinPreview
import com.example.splitwise.data.LedgerRepository
import com.example.splitwise.data.PhoneNumbers
import com.example.splitwise.data.Reauthentication
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.newId
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.domain.ledger.ExpensePolicy
import com.example.splitwise.domain.ledger.LedgerCalculator
import com.example.splitwise.domain.ledger.MembershipPolicy
import com.example.splitwise.domain.ledger.PersonBalance
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.ledger.personBalance
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [userBalance] and [totalSpend] are in the group's currency. [members] are the registered members
 * followed by the group's guests as `Member(isGuest = true)`, so both can be shown, paid by and split with.
 * [pendingInvites] are the group's pending invitations the user can see (the ones they sent).
 * [events]: the group's activity log (created, joined, left, ...), newest first.
 */
data class GroupUiModel(
    val group: Group,
    val members: List<Member>,
    val userBalance: Money,
    val totalSpend: Money,
    val pendingInvites: List<Invitation> = emptyList(),
    val events: List<GroupEvent> = emptyList()
)

/** A guest shown and split like a member; never a user account. */
fun Guest.asMember(): Member = Member(id = id, name = name, avatarColorHex = 0xFF757575, isGuest = true)

/** [balances]: where the user stands with the friend across every group and direct, per currency ([personBalance]). */
data class FriendUiModel(
    val member: Member,
    val balances: List<PersonBalance>
)

/** A settle-all save: what was recorded, and what wasn't with why, so a partial save is never silent. */
data class SettleAllResult(val saved: List<Settlement>, val failed: List<Pair<Settlement, Throwable>>)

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
    /** M7: soft-deleted expenses the user can still read (same visibility as [allExpenses]); never in balances. */
    val allDeletedExpenses: List<Expense> = emptyList(),
    val overallDebts: List<Debt> = emptyList(),
    /**
     * One entry per currency the user has activity in, ordered by currency code; a single zero entry in
     * the user's preferred currency when they have none yet, so Overview always has a balance panel.
     */
    val summaries: List<CurrencySummary> = emptyList(),
    /** Pending invitations addressed to the user. */
    val incomingInvitations: List<Invitation> = emptyList(),
    /** Invitations the user sent, any status. */
    val outgoingInvitations: List<Invitation> = emptyList(),
    /** False until the first state is computed from the repositories, so screens show loading, not empty or "no access". */
    val isLoaded: Boolean = false
) {
    /** [members] plus every guest of the user's groups: for resolving names in lists, never for friend pickers. */
    val displayMembers: List<Member> get() = members + groups.flatMap { g -> g.members.filter { it.isGuest } }
}

private data class RepoState(
    val currentUser: Member?,
    val members: List<Member>,
    val groups: List<Group>,
    val expenses: List<Expense>,
    val settlements: List<Settlement>,
    val invitations: List<Invitation> = emptyList(),
    val deletedExpenses: List<Expense> = emptyList(), // M7
    val groupEvents: List<GroupEvent> = emptyList()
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

    // ---- M8: offline & sync ----

    /** While false, online-only actions (expense edit/delete, group and invitation changes) are disabled. */
    val isOnline: StateFlow<Boolean> = ledgerRepository.isOnline
    /** Records written here that the server hasn't confirmed: rows show "Waiting to sync". */
    val pendingIds: StateFlow<Set<String>> = ledgerRepository.pendingIds
    /** "Couldn't sync": queued creates the server rejected. */
    val rejectedWrites: StateFlow<List<QueuedWrite>> = ledgerRepository.rejectedWrites

    fun discardRejectedWrite(id: String) = ledgerRepository.discardRejectedWrite(id)

    /** The rejected expense [id] rebuilt from its draft, for "Edit and retry" (same id = same idempotency key). */
    fun rejectedExpense(id: String): Expense? = rejectedWrites.value.find { it.id == id }?.expense?.toExpense(id)

    private val repoState = combine(
        authenticationRepository.currentUser,
        ledgerRepository.members,
        ledgerRepository.groups,
        ledgerRepository.expenses,
        ledgerRepository.settlements
    ) { currentUser, members, groups, expenses, settlements ->
        RepoState(currentUser, members, groups, expenses, settlements)
    }.combine(ledgerRepository.invitations) { repo, invitations -> repo.copy(invitations = invitations) }
        .combine(ledgerRepository.deletedExpenses) { repo, deleted -> repo.copy(deletedExpenses = deleted) } // M7
        .combine(ledgerRepository.groupEvents) { repo, events -> repo.copy(groupEvents = events) }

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
            val eventsByGroup = repo.groupEvents.groupBy { it.groupId }

            val groupUiModels = userGroups.map { group ->
                // A group's ledger is in its own currency; anything else is invalid data and left out.
                val zero = Money.zero(group.currency)
                val groupExpenses = repo.expenses.filter { it.groupId == group.id && it.total.currency == group.currency }
                val groupSettlements = repo.settlements.filter { it.groupId == group.id && it.amount.currency == group.currency }
                GroupUiModel(
                    group = group,
                    members = group.memberIds.mapNotNull { memberMap[it] } + group.guests.map { it.asMember() },
                    userBalance = ledgerCalculator.balances(groupExpenses, groupSettlements)[group.currency]?.get(currentUserId) ?: zero,
                    totalSpend = groupExpenses.fold(zero) { sum, e -> sum + e.total },
                    pendingInvites = repo.invitations.filter { it.groupId == group.id && it.status == InvitationStatus.PENDING },
                    events = eventsByGroup[group.id].orEmpty()
                )
            }

            // Direct (non-group) expense partners: their names resolve on those expenses even after unfriending.
            val directPartnerIds = repo.expenses
                .filter { it.groupId == null && currentUserId in it.participantIds }
                .flatMap { it.participantIds }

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

            // Simplified per context (each group, plus direct expenses) so every debt carries the
            // groupId a settlement of it must be recorded under.
            val simplifiedDebts = (userExpenses.map { it.groupId } + userSettlements.map { it.groupId }).distinct()
                .flatMap { groupId ->
                    // M6: direct debts are pairwise, exactly what a payment may settle (SettlementPolicy.outstanding).
                    if (groupId == null) SettlementPolicy.directDebts(currentUserId, userExpenses, userSettlements)
                    else ledgerCalculator.simplifiedDebts(
                        userExpenses.filter { it.groupId == groupId },
                        userSettlements.filter { it.groupId == groupId },
                        groupId
                    )
                }
                .filter { it.fromMemberId == currentUserId || it.toMemberId == currentUserId }

            // Friends: either side's friendIds (the link is mutual), plus anyone a direct balance is open with.
            // Unfriending is blocked while one is open, so a removed friend leaves the list.
            val friendIdsSet = (
                currentUser.friendIds +
                repo.members.filter { it.friendIds.contains(currentUserId) }.map { it.id } +
                simplifiedDebts.filter { it.groupId == null }.flatMap { listOf(it.fromMemberId, it.toMemberId) }
            ).filter { it != currentUserId }.toSet()

            // Multi-tenant: the user, friends, direct-expense partners and co-members: names for history and the source of
            // the people pickers. A direct partner may be a deleted account (Member.deleted): pickers leave it out.
            val allowedMemberIds = (friendIdsSet + directPartnerIds + userGroups.flatMap { it.memberIds } + currentUserId).distinct()
            val visibleMembers = allowedMemberIds.mapNotNull { memberMap[it] }

            // Every group and direct, so a friend who owes you in a group doesn't show as settled.
            val friendUiModels = friendIdsSet.mapNotNull { friendId ->
                memberMap[friendId]?.let { friend -> FriendUiModel(friend, personBalance(currentUserId, friend.id, simplifiedDebts)) }
            }

            val summaries = ledgerCalculator.balances(userExpenses, userSettlements).mapNotNull { (currency, ledger) ->
                val net = ledger[currentUserId] ?: return@mapNotNull null
                val inCurrency = simplifiedDebts.filter { it.amount.currency == currency }
                val zero = Money.zero(currency)
                CurrencySummary(
                    net = net,
                    youAreOwed = inCurrency.filter { it.toMemberId == currentUserId }.fold(zero) { sum, d -> sum + d.amount },
                    youOwe = inCurrency.filter { it.fromMemberId == currentUserId }.fold(zero) { sum, d -> sum + d.amount }
                )
            }.ifEmpty { Money.zero(currentUser.preferredCurrency).let { listOf(CurrencySummary(it, it, it)) } }

            SplitwiseUiState(
                currentUser = currentUser,
                members = visibleMembers,
                friends = friendUiModels,
                groups = groupUiModels,
                allExpenses = userExpenses,
                allSettlements = userSettlements,
                allDeletedExpenses = repo.deletedExpenses.filter { exp -> // M7: same visibility as userExpenses
                    (exp.groupId != null && userGroupIds.contains(exp.groupId)) || currentUserId in exp.participantIds
                },
                overallDebts = simplifiedDebts,
                summaries = summaries,
                incomingInvitations = repo.invitations.filter {
                    it.invitedBy != currentUserId && it.status == InvitationStatus.PENDING &&
                        it.email == Invitation.normalize(currentUser.email)
                },
                outgoingInvitations = repo.invitations.filter { it.invitedBy == currentUserId },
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

    // ---- M9: account & privacy ----
    val sessionState get() = authenticationRepository.sessionState
    suspend fun updateProfile(name: String) = authenticationRepository.updateProfile(name)
    suspend fun updateDefaultCurrency(code: String) = authenticationRepository.updateDefaultCurrency(code)
    fun securityInfo() = authenticationRepository.securityInfo()
    suspend fun changePassword(current: String, new: String) = authenticationRepository.changePassword(current, new)

    // Account deletion runs in this scope, not the screen's, so a rotation mid-way loses neither it nor its result.
    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting.asStateFlow()
    private val _deletion = MutableStateFlow<AccountDeletionResult?>(null)
    /** The last attempt's outcome; null before one, or once cleared. */
    val deletion: StateFlow<AccountDeletionResult?> = _deletion.asStateFlow()

    /** In the caller's scope, not this one: Android's web flow holds the Activity. Null once proven. */
    suspend fun reauthenticateWithApple(apple: AppleSignInProvider) = authenticationRepository.reauthenticateWithApple(apple)

    /** [onDone] runs once the account is gone; the screen has left by then, so it must not hold the Activity. */
    fun deleteAccount(proof: Reauthentication, onDone: () -> Unit) {
        if (_deleting.value) return
        _deleting.value = true
        _deletion.value = null
        viewModelScope.launch {
            val result = authenticationRepository.deleteAccount(proof)
            if (result == AccountDeletionResult.Done) onDone()
            _deletion.value = result
            _deleting.value = false
        }
    }

    /** Clears the last outcome, except "data removed, sign-in not": that stays until a retry. */
    fun clearDeletionResult() {
        if ((_deletion.value as? AccountDeletionResult.Failed)?.dataRemoved != true) _deletion.value = null
    }

    // ---- Phone lookup ----
    suspend fun loadPhone() = authenticationRepository.loadPhone()
    suspend fun updatePhone(raw: String) = authenticationRepository.updatePhone(raw)
    suspend fun findUserByPhone(raw: String) = ledgerRepository.findUserByPhone(raw)

    /** The registered user [query] names exactly: an email (matched in the synced profiles) or a phone number; else null. */
    suspend fun findUser(query: String): Member? {
        val q = query.trim()
        return when {
            '@' in q -> Invitation.normalize(q).let { email -> ledgerRepository.members.value.find { Invitation.normalize(it.email) == email } }
            PhoneNumbers.looksLikePhone(q) -> ledgerRepository.findUserByPhone(q).getOrNull()
            else -> null
        }
    }

    // ---- M4: groups, guests, invitations ----

    suspend fun createGroup(group: Group, inviteEmails: List<String>): Result<Group> =
        ledgerRepository.createGroup(group, inviteEmails)

    suspend fun updateGroup(groupId: String, name: String, category: GroupCategory): Result<Unit> =
        ledgerRepository.updateGroup(groupId, name, category)

    suspend fun addGuest(groupId: String, name: String): Result<Guest> = ledgerRepository.addGuest(groupId, name)

    suspend fun inviteToGroup(groupId: String, email: String): Result<Invitation> = ledgerRepository.inviteToGroup(groupId, email)

    /** Owner only: a friend or co-member joins the group directly. */
    suspend fun addToGroup(groupId: String, memberId: String): Result<Unit> = ledgerRepository.addToGroup(groupId, memberId)

    suspend fun removeFromGroup(groupId: String, memberOrGuestId: String): Result<Unit> =
        ledgerRepository.removeFromGroup(groupId, memberOrGuestId)

    suspend fun leaveGroup(groupId: String): Result<Unit> = ledgerRepository.leaveGroup(groupId)

    suspend fun deleteGroup(groupId: String): Result<Unit> = ledgerRepository.deleteGroup(groupId)

    suspend fun acceptInvitation(invitationId: String): Result<Unit> = ledgerRepository.acceptInvitation(invitationId)

    suspend fun declineInvitation(invitationId: String): Result<Unit> = ledgerRepository.declineInvitation(invitationId)

    suspend fun deleteInvitation(invitationId: String): Result<Unit> = ledgerRepository.deleteInvitation(invitationId)

    // ---- Join links ----

    /** The group's shareable join URL (created on first use). */
    suspend fun joinLink(groupId: String): Result<String> = ledgerRepository.joinLink(groupId)

    /** Owner only: a new URL; every earlier link stops working. */
    suspend fun resetJoinLink(groupId: String): Result<String> = ledgerRepository.resetJoinLink(groupId)

    suspend fun previewJoinLink(token: String): Result<JoinPreview> = ledgerRepository.previewJoinLink(token)

    /**
     * Joins and returns the group id once the group is in [uiState] (or after a few seconds), so its
     * detail screen opens on the group rather than on "no access" while the listener catches up.
     */
    suspend fun joinByLink(token: String): Result<String> = ledgerRepository.joinByLink(token).onSuccess { groupId ->
        withTimeoutOrNull(10_000) { uiState.first { state -> state.groups.any { it.group.id == groupId } } }
    }

    /** True while [memberId] owes or is owed anything in [groupId]; removing them is blocked then. */
    fun hasOpenBalance(groupId: String, memberId: String): Boolean {
        val group = ledgerRepository.groups.value.firstOrNull { it.id == groupId } ?: return false
        return MembershipPolicy.hasOpenBalance(memberId, group, ledgerRepository.expenses.value, ledgerRepository.settlements.value)
    }

    /** Why the signed-in user can't leave [groupId] right now (owner, or open balance), or null if they can. */
    fun leaveBlockedReason(groupId: String): String? = blockedReason(groupId, MembershipPolicy::requireCanLeave)

    /** Why the signed-in user can't delete [groupId] right now (not the owner, or open balance), or null if they can. */
    fun deleteBlockedReason(groupId: String): String? = blockedReason(groupId, MembershipPolicy::requireCanDelete)

    private fun blockedReason(groupId: String, check: (String, Group, List<Expense>, List<Settlement>) -> Unit): String? {
        val group = ledgerRepository.groups.value.firstOrNull { it.id == groupId } ?: return null
        val userId = authenticationRepository.currentUser.value?.id ?: return null
        return runCatching { check(userId, group, ledgerRepository.expenses.value, ledgerRepository.settlements.value) }
            .exceptionOrNull()?.message
    }

    suspend fun addExpense(expense: Expense): Result<Expense> = ledgerRepository.addExpense(expense)

    /** Soft delete; [restoreExpense] undoes it. */
    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        return ledgerRepository.deleteExpense(expenseId)
    }

    // ---- M5: expense detail / correction (shared by the composer and detail screens) ----

    /** A live (not deleted) expense the signed-in user can see. */
    fun findExpense(expenseId: String): Expense? = ledgerRepository.expenses.value.find { it.id == expenseId }

    fun canModifyExpense(expense: Expense): Boolean {
        val userId = authenticationRepository.currentUser.value?.id ?: return false
        return ExpensePolicy.canModify(expense, expense.groupId?.let(ledgerRepository::getGroup), userId)
    }

    /** Fails with [com.example.splitwise.data.model.ExpenseConflictException] when someone else edited it first. */
    suspend fun updateExpense(updated: Expense, expectedVersion: Int, reason: String): Result<Expense> =
        ledgerRepository.updateExpense(updated, expectedVersion, reason)

    suspend fun restoreExpense(expenseId: String): Result<Unit> = ledgerRepository.restoreExpense(expenseId)

    suspend fun loadRevisions(expenseId: String): Result<List<ExpenseRevision>> = ledgerRepository.loadRevisions(expenseId)

    suspend fun settleUp(settlement: Settlement): Result<Settlement> = ledgerRepository.addSettlement(settlement)

    // ---- M6: settlements (record payment composer, settlement detail, reversal) ----

    /** The most [fromId] can pay [toId] in [currency] in that context (zero when nothing is owed). */
    fun outstanding(fromId: String, toId: String, currency: CurrencyCode, groupId: String?): Money =
        SettlementPolicy.outstanding(fromId, toId, currency, groupId, ledgerRepository.expenses.value, ledgerRepository.settlements.value)

    /**
     * The signed-in user's open debts (either direction) the composer can start from, optionally within one group or
     * with one person (in any group or direct).
     */
    fun settleableDebts(groupId: String?, personId: String?): List<Debt> = uiState.value.overallDebts.filter { debt ->
        when {
            groupId != null -> debt.groupId == groupId
            personId != null -> personId in setOf(debt.fromMemberId, debt.toMemberId)
            else -> true
        }
    }

    /**
     * "Settle up with [personId]" everywhere: plans one payment per context from the debts as they are now
     * ([SettlementPolicy.settleAllWith]) and records each through [settleUp], so each is checked against overpayment.
     * Goes on past a failure, so the result says exactly which were and weren't recorded; a retry plans again from
     * what's still owed, so the recorded ones aren't paid twice.
     */
    suspend fun settleAllWith(personId: String, timestamp: Long, note: String): SettleAllResult {
        val userId = authenticationRepository.currentUser.value?.id ?: return SettleAllResult(emptyList(), emptyList())
        val results = SettlementPolicy.settleAllWith(userId, personId, uiState.value.overallDebts, timestamp, ::newId, note)
            .map { it to settleUp(it) }
        return SettleAllResult(
            saved = results.mapNotNull { (_, result) -> result.getOrNull() },
            failed = results.mapNotNull { (settlement, result) -> result.exceptionOrNull()?.let { settlement to it } },
        )
    }

    fun findSettlement(settlementId: String): Settlement? = ledgerRepository.settlements.value.find { it.id == settlementId }

    fun canReverse(settlement: Settlement): Boolean {
        val userId = authenticationRepository.currentUser.value?.id ?: return false
        return SettlementPolicy.canReverse(settlement, userId, ledgerRepository.settlements.value)
    }

    suspend fun reverseSettlement(settlementId: String, reason: String): Result<Settlement> =
        ledgerRepository.reverseSettlement(settlementId, reason)

    suspend fun addFriendByEmail(email: String, nameIfNew: String = ""): com.example.splitwise.data.AddFriendResult {
        return ledgerRepository.addFriendByEmail(email, nameIfNew)
    }

    suspend fun removeFriend(friendId: String): Result<Unit> = ledgerRepository.removeFriend(friendId)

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
}
