package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.money.Money
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/** `expenses/{expenseId}` (schema v2, docs/FIRESTORE_SCHEMA.md) <-> [Expense]. */
internal object ExpenseDto {
    const val COLLECTION = "expenses"
    const val PARTICIPANT_IDS = "participantIds"

    private const val ID = "id"
    private const val GROUP_ID = "groupId"
    private const val TITLE = "title"
    private const val CURRENCY = "currency"
    private const val TOTAL_MINOR = "totalMinor"
    private const val PAID_BY_ID = "paidById"
    private const val SPLITS = "splits"
    private const val SPLIT_MEMBER_ID = "memberId"
    private const val SPLIT_AMOUNT_MINOR = "amountMinor"
    private const val CATEGORY = "category"
    private const val TIMESTAMP = "timestamp"
    private const val NOTES = "notes"
    private const val CREATED_BY = "createdBy"
    private const val CREATED_AT = "createdAt"

    fun fromSnapshot(doc: DocumentSnapshot): Expense? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /**
     * Null for legacy (non-v2) or malformed documents: missing fields, non-integer amounts, an
     * unsupported currency, or anything [LedgerValidation] rejects (e.g. splits that don't sum to
     * the total). A direct expense is stored with `groupId: ""` and reads back as null.
     */
    fun fromMap(docId: String, data: Map<String, Any?>): Expense? = try {
        if (!data.isSchemaV2()) null else {
            val currency = data.requireCurrency(CURRENCY)
            val splits = (data[SPLITS] as? List<*> ?: throw IllegalArgumentException("splits is not a list")).map {
                @Suppress("UNCHECKED_CAST")
                val split = it as? Map<String, Any?> ?: throw IllegalArgumentException("split is not a map")
                Split(split.requireString(SPLIT_MEMBER_ID), Money(split.requireInt(SPLIT_AMOUNT_MINOR), currency))
            }
            Expense(
                id = data.requireString(ID),
                groupId = data.requireString(GROUP_ID).ifEmpty { null },
                title = data.requireString(TITLE),
                total = Money(data.requireInt(TOTAL_MINOR), currency),
                paidById = data.requireString(PAID_BY_ID),
                splits = splits,
                category = enumOr(data.string(CATEGORY), ExpenseCategory.OTHER),
                timestamp = data.long(TIMESTAMP) ?: throw IllegalArgumentException("timestamp is missing"),
                notes = data.requireString(NOTES),
                createdBy = data.requireString(CREATED_BY)
            ).also {
                require(it.id == docId) { "id != document ID" }
                LedgerValidation.requireValid(it, it.createdBy)
            }
        }
    } catch (e: Exception) {
        null
    }

    /** The create payload. `participantIds` lets rules scope list queries; `createdAt` is server time. */
    fun toMap(expense: Expense): Map<String, Any?> = mapOf(
        ID to expense.id,
        GROUP_ID to (expense.groupId ?: ""),
        TITLE to expense.title,
        CURRENCY to expense.total.currency.code,
        TOTAL_MINOR to expense.total.minorUnits,
        PAID_BY_ID to expense.paidById,
        SPLITS to expense.splits.map { mapOf(SPLIT_MEMBER_ID to it.memberId, SPLIT_AMOUNT_MINOR to it.amount.minorUnits) },
        PARTICIPANT_IDS to expense.participantIds,
        CATEGORY to expense.category.name,
        TIMESTAMP to expense.timestamp,
        NOTES to expense.notes,
        CREATED_BY to expense.createdBy,
        CREATED_AT to FieldValue.serverTimestamp(),
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION
    )
}
