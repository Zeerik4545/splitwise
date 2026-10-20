package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Money

enum class ExpenseCategory(val displayName: String) {
    FOOD_AND_DRINKS("Food & Drinks"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    ENTERTAINMENT("Entertainment"),
    RENT_AND_UTILITIES("Rent & Utilities"),
    SHOPPING("Shopping"),
    OTHER("General")
}

/** How the split was entered, so an edit reopens the same editor. */
enum class SplitMethodKind { EQUAL, EXACT, PERCENTAGE, SHARES }

/** One member's share of an expense, in the expense's currency. */
data class Split(
    val memberId: String,
    val amount: Money
)

/**
 * [id] is client-generated and doubles as the idempotency key. [groupId] is null for a direct
 * (person-to-person) expense. [timestamp] is the user-selected date; [createdBy] is set by the repository.
 */
data class Expense(
    val id: String,
    val groupId: String?,
    val title: String,
    val total: Money,
    val paidById: String,
    val splits: List<Split>,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = "",
    val createdBy: String = "",
    val splitMethod: SplitMethodKind = SplitMethodKind.EQUAL,
    /** Inputs for non-equal methods (EXACT: minor units, PERCENTAGE: basis points, SHARES: weights) by member id. */
    val splitInputs: Map<String, Long> = emptyMap(),
    /** Starts at 1; every edit, delete or restore increments it (optimistic concurrency). */
    val version: Int = 1,
    /** Soft-deleted: hidden from lists and balances, kept for history and undo. */
    val deleted: Boolean = false,
    val updatedBy: String = "",
    val updatedAt: Long? = null
) {
    /** Payer + split members, deduplicated. Stored as `participantIds`. */
    val participantIds: List<String> get() = (listOf(paidById) + splits.map { it.memberId }).distinct()
}

enum class RevisionKind { EDITED, DELETED, RESTORED }

/** One change to an expense. [before] is the expense as it was at version [version] - 1. */
data class ExpenseRevision(
    val expenseId: String,
    val version: Int,
    val kind: RevisionKind,
    val editedBy: String,
    val editedAt: Long?,
    val reason: String,
    val before: Expense
)

/** Someone else changed the expense since it was loaded; [latest] is the current version. */
class ExpenseConflictException(val latest: Expense) :
    IllegalStateException("Someone else changed this expense. Review their version and try again.")
