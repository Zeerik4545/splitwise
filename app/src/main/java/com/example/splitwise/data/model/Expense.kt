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
    val createdBy: String = ""
) {
    /** Payer + split members, deduplicated. Stored as `participantIds`. */
    val participantIds: List<String> get() = (listOf(paidById) + splits.map { it.memberId }).distinct()
}
