package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.money.Money
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/** `expenses/{expenseId}` (schema v2 + M5 fields, docs/FIRESTORE_SCHEMA.md) <-> [Expense]. */
internal object ExpenseDto {
    const val COLLECTION = "expenses"
    const val PARTICIPANT_IDS = "participantIds"

    private const val ID = "id"
    const val GROUP_ID = "groupId"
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
    private const val SPLIT_METHOD = "splitMethod"
    private const val SPLIT_INPUTS = "splitInputs"
    const val VERSION = "version"
    const val DELETED = "deleted"
    private const val UPDATED_BY = "updatedBy"
    private const val UPDATED_AT = "updatedAt"

    fun fromSnapshot(doc: DocumentSnapshot): Expense? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /**
     * Null for legacy (non-v2) or malformed documents: missing fields, non-integer amounts, an
     * unsupported currency, or anything [LedgerValidation] rejects (e.g. splits that don't sum to
     * the total). A direct expense is stored with `groupId: ""` and reads back as null. Pre-M5 v2
     * documents read as version 1, not deleted, EQUAL split. The creator need not be a participant:
     * an edit (by the group owner, say) may take them out of the split.
     */
    fun fromMap(docId: String, data: Map<String, Any?>): Expense? = try {
        if (!data.isSchemaV2()) null else {
            content(data, data.requireString(ID), data.requireString(GROUP_ID).ifEmpty { null }, data.requireString(CREATED_BY)).copy(
                version = data.long(VERSION)?.toInt() ?: 1,
                updatedBy = data.string(UPDATED_BY) ?: "",
                updatedAt = data.millis(UPDATED_AT)
            ).also { require(it.id == docId) { "id != document ID" } }
        }
    } catch (e: Exception) {
        null
    }

    /** The content fields of [data] (an expense or a revision's `before`) as a validated [Expense] with the given identity. */
    internal fun content(data: Map<String, Any?>, id: String, groupId: String?, createdBy: String): Expense {
        val currency = data.requireCurrency(CURRENCY)
        val splits = (data[SPLITS] as? List<*> ?: throw IllegalArgumentException("splits is not a list")).map {
            @Suppress("UNCHECKED_CAST")
            val split = it as? Map<String, Any?> ?: throw IllegalArgumentException("split is not a map")
            Split(split.requireString(SPLIT_MEMBER_ID), Money(split.requireInt(SPLIT_AMOUNT_MINOR), currency))
        }
        val inputs = data.field<Map<*, *>>(SPLIT_INPUTS).orEmpty().entries.associate { (k, v) ->
            val amount = when (v) {
                is Long -> v
                is Int -> v.toLong()
                else -> throw IllegalArgumentException("splitInputs value is not an integer")
            }
            (k as? String ?: throw IllegalArgumentException("splitInputs key is not a string")) to amount
        }
        return Expense(
            id = id,
            groupId = groupId,
            title = data.requireString(TITLE),
            total = Money(data.requireInt(TOTAL_MINOR), currency),
            paidById = data.requireString(PAID_BY_ID),
            splits = splits,
            category = data.string(CATEGORY)?.let(ExpenseCategory::of) ?: ExpenseCategory.OTHER,
            timestamp = data.long(TIMESTAMP) ?: throw IllegalArgumentException("timestamp is missing"),
            notes = data.requireString(NOTES),
            createdBy = createdBy,
            splitMethod = enumOr(data.string(SPLIT_METHOD), SplitMethodKind.EQUAL),
            splitInputs = inputs,
            deleted = data.field<Boolean>(DELETED) ?: false
        ).also { LedgerValidation.requireValidContent(it) }
    }

    /** The fields an edit may change (docs/FIRESTORE_SCHEMA.md "M5 additions"), minus `participantIds`. */
    private fun contentMap(expense: Expense): Map<String, Any?> = mapOf(
        TITLE to expense.title,
        TOTAL_MINOR to expense.total.minorUnits,
        PAID_BY_ID to expense.paidById,
        SPLITS to expense.splits.map { mapOf(SPLIT_MEMBER_ID to it.memberId, SPLIT_AMOUNT_MINOR to it.amount.minorUnits) },
        CATEGORY to expense.category.value,
        TIMESTAMP to expense.timestamp,
        NOTES to expense.notes,
        SPLIT_METHOD to expense.splitMethod.name,
        SPLIT_INPUTS to expense.splitInputs
    )

    /** The create payload. `participantIds` lets rules scope list queries; `createdAt` is server time. */
    fun toMap(expense: Expense): Map<String, Any?> = contentMap(expense) + mapOf(
        ID to expense.id,
        GROUP_ID to (expense.groupId ?: ""),
        CURRENCY to expense.total.currency.code,
        PARTICIPANT_IDS to expense.participantIds,
        CREATED_BY to expense.createdBy,
        CREATED_AT to FieldValue.serverTimestamp(),
        VERSION to 1L,
        DELETED to false,
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION
    )

    /** An edit's update: the content of [after], its new `version`, and who/when. */
    fun editMap(after: Expense, editorId: String): Map<String, Any?> =
        contentMap(after) + (PARTICIPANT_IDS to after.participantIds) + stamp(after.version, editorId)

    /** A delete/restore update: only `deleted` flips. */
    fun deletedMap(deleted: Boolean, newVersion: Int, editorId: String): Map<String, Any?> =
        mapOf(DELETED to deleted) + stamp(newVersion, editorId)

    private fun stamp(newVersion: Int, editorId: String) = mapOf(
        VERSION to newVersion.toLong(),
        UPDATED_BY to editorId,
        UPDATED_AT to FieldValue.serverTimestamp()
    )

    /** A revision's `before`: the content fields plus `currency` and `deleted`. */
    fun beforeMap(expense: Expense): Map<String, Any?> =
        contentMap(expense) + mapOf(CURRENCY to expense.total.currency.code, DELETED to expense.deleted)
}

/** `expenses/{expenseId}/revisions/{version}` <-> [ExpenseRevision]. */
internal object ExpenseRevisionDto {
    const val COLLECTION = "revisions"
    const val VERSION = "version"

    private const val EXPENSE_ID = "expenseId"
    private const val KIND = "kind"
    private const val EDITED_BY = "editedBy"
    private const val EDITED_AT = "editedAt"
    private const val REASON = "reason"
    private const val BEFORE = "before"

    /** [before] is the expense at `newVersion - 1`; `editedAt` is server time. */
    fun toMap(before: Expense, newVersion: Int, kind: RevisionKind, editorId: String, reason: String): Map<String, Any?> = mapOf(
        EXPENSE_ID to before.id,
        VERSION to newVersion.toLong(),
        KIND to kind.name,
        EDITED_BY to editorId,
        EDITED_AT to FieldValue.serverTimestamp(),
        REASON to reason,
        BEFORE to ExpenseDto.beforeMap(before),
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION
    )

    fun fromSnapshot(doc: DocumentSnapshot, parent: Expense): ExpenseRevision? =
        doc.mapOrSkip("${ExpenseDto.COLLECTION}/${parent.id}/$COLLECTION") { _, data -> fromMap(data, parent) }

    /** `before` takes its id, group and creator from [parent] (they never change). Null when malformed. */
    fun fromMap(data: Map<String, Any?>, parent: Expense): ExpenseRevision? = try {
        require(data.isSchemaV2() && data.requireString(EXPENSE_ID) == parent.id)
        val version = data.requireInt(VERSION).toInt()
        @Suppress("UNCHECKED_CAST")
        val before = data.field<Map<*, *>>(BEFORE) as? Map<String, Any?> ?: throw IllegalArgumentException("before is missing")
        ExpenseRevision(
            expenseId = parent.id,
            version = version,
            kind = RevisionKind.valueOf(data.requireString(KIND)),
            editedBy = data.requireString(EDITED_BY),
            editedAt = data.millis(EDITED_AT),
            reason = data.requireString(REASON),
            before = ExpenseDto.content(before, parent.id, parent.groupId, parent.createdBy).copy(version = version - 1)
        )
    } catch (e: Exception) {
        null
    }
}

/** A Firestore timestamp as epoch millis; null when absent or still a pending server timestamp. */
private fun Map<String, Any?>.millis(key: String): Long? = (this[key] as? Timestamp)?.toDate()?.time
