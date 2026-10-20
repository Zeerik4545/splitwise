package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group

/** Who may correct an expense (docs/PLAN.md §1 "Expense edits", "Deletion"). */
object ExpensePolicy {
    const val MAX_REASON_LENGTH = 200

    /** The creator, or the owner of the expense's group. */
    fun canModify(expense: Expense, group: Group?, userId: String): Boolean =
        userId == expense.createdBy || (group != null && group.createdBy == userId)

    /** Edits change content only; identity, currency, group, creator and deletion state stay as they were. */
    fun requireValidEdit(before: Expense, after: Expense, group: Group?, userId: String, reason: String) {
        require(canModify(before, group, userId)) { "Only the person who added this expense or the group owner can change it" }
        require(!before.deleted) { "This expense was deleted" }
        require(after.id == before.id && after.groupId == before.groupId && after.createdBy == before.createdBy) {
            "An edit can't move an expense to another group or person"
        }
        require(after.total.currency == before.total.currency) { "An edit can't change the currency" }
        require(reason.isNotBlank()) { "Say briefly why you're changing it" }
        require(reason.length <= MAX_REASON_LENGTH) { "Keep the reason under $MAX_REASON_LENGTH characters" }
        LedgerValidation.requireValidContent(after)
        group?.let { MembershipPolicy.requireGroupParticipants(after, it) }
    }
}
