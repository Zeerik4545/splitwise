package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.google.firebase.firestore.DocumentSnapshot

/** `expenses/{expenseId}` (schema v1) <-> [Expense]. */
internal object ExpenseDto {
    const val COLLECTION = "expenses"
    const val PARTICIPANT_IDS = "participantIds"

    private const val ID = "id"
    private const val GROUP_ID = "groupId"
    private const val TITLE = "title"
    private const val TOTAL_AMOUNT = "totalAmount"
    private const val PAID_BY_ID = "paidById"
    private const val SPLITS = "splits"
    private const val SPLIT_MEMBER_ID = "memberId"
    private const val SPLIT_AMOUNT = "amount"
    private const val CATEGORY = "category"
    private const val TIMESTAMP = "timestamp"
    private const val NOTES = "notes"

    fun fromSnapshot(doc: DocumentSnapshot): Expense? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /**
     * Null when `title` or `paidById` is missing or a field has the wrong type. Splits without a
     * memberId are dropped. A direct expense is stored with `groupId: ""` and reads back as "".
     */
    fun fromMap(docId: String, data: Map<String, Any?>): Expense? = try {
        val title = data.string(TITLE)
        val paidById = data.string(PAID_BY_ID)
        if (title == null || paidById == null) null else Expense(
            id = data.string(ID) ?: docId,
            groupId = data.string(GROUP_ID),
            title = title,
            totalAmount = data.double(TOTAL_AMOUNT) ?: 0.0,
            paidById = paidById,
            splits = splitsFrom(data[SPLITS]),
            category = enumOr(data.string(CATEGORY), ExpenseCategory.OTHER),
            timestamp = data.long(TIMESTAMP) ?: System.currentTimeMillis(),
            notes = data.string(NOTES) ?: ""
        )
    } catch (e: Exception) {
        null
    }

    @Suppress("UNCHECKED_CAST")
    private fun splitsFrom(raw: Any?): List<Split> =
        (raw as? List<Map<String, Any>> ?: emptyList()).mapNotNull { s ->
            val memberId = s[SPLIT_MEMBER_ID] as? String ?: return@mapNotNull null
            Split(memberId = memberId, amount = (s[SPLIT_AMOUNT] as? Number)?.toDouble() ?: 0.0)
        }

    /** `participantIds` (payer + split members) is derived, so security rules can scope list queries. */
    fun toMap(expense: Expense): Map<String, Any?> = mapOf(
        ID to expense.id,
        GROUP_ID to (expense.groupId ?: ""),
        TITLE to expense.title,
        TOTAL_AMOUNT to expense.totalAmount,
        PAID_BY_ID to expense.paidById,
        SPLITS to expense.splits.map { mapOf(SPLIT_MEMBER_ID to it.memberId, SPLIT_AMOUNT to it.amount) },
        PARTICIPANT_IDS to (expense.splits.map { it.memberId } + expense.paidById).distinct(),
        CATEGORY to expense.category.name,
        TIMESTAMP to expense.timestamp,
        NOTES to expense.notes
    )
}
