package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement

/**
 * Group membership rules shared by every repository (docs/PLAN.md §1 "Member removal", schema "M4 additions").
 * Checks throw [IllegalArgumentException] with a message that can be shown to the user.
 */
object MembershipPolicy {
    const val MAX_GUESTS = 50

    /** Ids allowed to appear as payer or split member in this group's expenses: members and guests. */
    fun participantIds(group: Group): Set<String> = (group.memberIds + group.guests.map(Guest::id)).toSet()

    /** True when [memberId] is owed or owes anything, in any currency, within [group]. */
    fun hasOpenBalance(memberId: String, group: Group, expenses: List<Expense>, settlements: List<Settlement>): Boolean =
        LedgerCalculator()
            .balances(expenses.filter { it.groupId == group.id }, settlements.filter { it.groupId == group.id })
            .values.any { perMember -> perMember[memberId]?.isZero == false }

    /** A group expense may only involve the group's members and guests. */
    fun requireGroupParticipants(expense: Expense, group: Group) {
        val allowed = participantIds(group)
        require(expense.paidById in allowed) { "The payer must be a member or guest of ${group.name}" }
        require(expense.splits.all { it.memberId in allowed }) { "Everyone in the split must be a member or guest of ${group.name}" }
    }

    /** Leaving or being removed is blocked while a balance is open; the owner can't leave or be removed. */
    fun requireCanLeave(memberId: String, group: Group, expenses: List<Expense>, settlements: List<Settlement>) {
        require(memberId != group.createdBy) { "The group owner can't leave ${group.name}" }
        require(!hasOpenBalance(memberId, group, expenses, settlements)) {
            "Settle all balances in ${group.name} before leaving or removing this person"
        }
    }
}
