package com.example.splitwise.data.sync

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.serialization.Serializable

/** How a write ended for its caller: acknowledged by the server, or applied locally and queued. */
enum class WriteOutcome { Confirmed, Pending }

/**
 * A create (or friend link) that went out while the server couldn't confirm it. Persisted per user so
 * it survives restarts: while [error] is null it is still waiting; once the server rejected it, [error]
 * is set and it shows in "Couldn't sync" until the user retries or discards it.
 */
@Serializable
data class QueuedWrite(
    val kind: Kind,
    /** The record's id (the idempotency key); a retry reuses it. */
    val id: String,
    /** What the user called it (expense title, group name, invitee email); "" when there's nothing to show. */
    val label: String = "",
    /** Firestore path of the created document, checked after a restart; null when there is no document to check. */
    val path: String? = null,
    /** Expense creates only: the draft "Edit and retry" reopens. */
    val expense: ExpenseDraft? = null,
    val error: String? = null,
) {
    enum class Kind { EXPENSE, SETTLEMENT, GROUP, INVITATION, FRIEND }

    companion object {
        fun expense(e: Expense) = QueuedWrite(Kind.EXPENSE, e.id, e.title, expense = ExpenseDraft.of(e))
    }
}

/** The fields of an expense the composer needs to rebuild it; ids and money in plain types. */
@Serializable
data class ExpenseDraft(
    val groupId: String?,
    val title: String,
    val totalMinor: Long,
    val currency: String,
    val paidById: String,
    /** memberId → minor units, in split order. */
    val splits: Map<String, Long>,
    val category: ExpenseCategory,
    val timestamp: Long,
    val notes: String,
    val splitMethod: SplitMethodKind,
    val splitInputs: Map<String, Long>,
) {
    /** Null if the currency is no longer supported. */
    fun toExpense(id: String): Expense? = Currencies.fromCode(currency)?.let { c ->
        Expense(
            id = id, groupId = groupId, title = title, total = Money(totalMinor, c), paidById = paidById,
            splits = splits.map { (member, minor) -> Split(member, Money(minor, c)) },
            category = category, timestamp = timestamp, notes = notes, splitMethod = splitMethod, splitInputs = splitInputs,
        )
    }

    companion object {
        fun of(e: Expense) = ExpenseDraft(
            groupId = e.groupId, title = e.title, totalMinor = e.total.minorUnits, currency = e.total.currency.code,
            paidById = e.paidById, splits = e.splits.associate { it.memberId to it.amount.minorUnits },
            category = e.category, timestamp = e.timestamp, notes = e.notes, splitMethod = e.splitMethod, splitInputs = e.splitInputs,
        )
    }
}
