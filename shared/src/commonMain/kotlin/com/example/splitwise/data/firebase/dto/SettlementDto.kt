package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.domain.money.Money
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldValue

/** `settlements/{settlementId}` (schema v2, docs/FIRESTORE_SCHEMA.md) <-> [Settlement]. */
internal object SettlementDto {
    const val COLLECTION = "settlements"
    const val PARTICIPANT_IDS = "participantIds"

    private const val ID = "id"
    const val GROUP_ID = "groupId"
    private const val CURRENCY = "currency"
    private const val AMOUNT_MINOR = "amountMinor"
    private const val FROM_MEMBER_ID = "fromMemberId"
    private const val TO_MEMBER_ID = "toMemberId"
    private const val TIMESTAMP = "timestamp"
    private const val CREATED_BY = "createdBy"
    private const val CREATED_AT = "createdAt"
    // M6
    private const val NOTE = "note"
    private const val REVERSAL_OF = "reversalOf"
    private const val REASON = "reason"

    fun fromSnapshot(doc: DocumentSnapshot): Settlement? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /**
     * Null for legacy (non-v2) or malformed documents. Direct settlements (`groupId: ""`) read back as null.
     * Pre-M6 docs have no `note` (read as ""); only reversals carry `reversalOf` + `reason`.
     */
    fun fromMap(docId: String, data: Map<String, Any?>): Settlement? = try {
        if (!data.isSchemaV2()) null else Settlement(
            id = data.requireString(ID),
            groupId = data.requireString(GROUP_ID).ifEmpty { null },
            fromMemberId = data.requireString(FROM_MEMBER_ID),
            toMemberId = data.requireString(TO_MEMBER_ID),
            amount = Money(data.requireInt(AMOUNT_MINOR), data.requireCurrency(CURRENCY)),
            timestamp = data.long(TIMESTAMP) ?: throw IllegalArgumentException("timestamp is missing"),
            createdBy = data.requireString(CREATED_BY),
            note = data.string(NOTE).orEmpty(),
            reversalOf = data.string(REVERSAL_OF),
            reason = data.string(REASON).orEmpty()
        ).also {
            require(it.id == docId) { "id != document ID" }
            LedgerValidation.requireValid(it, it.createdBy)
        }
    } catch (e: Exception) {
        null
    }

    /** The create payload. `participantIds` is exactly [from, to]; `createdAt` is server time; reversal fields only on a reversal. */
    fun toMap(settlement: Settlement): Map<String, Any?> = mapOf(
        ID to settlement.id,
        GROUP_ID to (settlement.groupId ?: ""),
        CURRENCY to settlement.amount.currency.code,
        AMOUNT_MINOR to settlement.amount.minorUnits,
        FROM_MEMBER_ID to settlement.fromMemberId,
        TO_MEMBER_ID to settlement.toMemberId,
        PARTICIPANT_IDS to listOf(settlement.fromMemberId, settlement.toMemberId),
        TIMESTAMP to settlement.timestamp,
        CREATED_BY to settlement.createdBy,
        CREATED_AT to FieldValue.serverTimestamp,
        SCHEMA_VERSION to CURRENT_SCHEMA_VERSION,
        NOTE to settlement.note
    ) + settlement.reversalOf?.let { mapOf(REVERSAL_OF to it, REASON to settlement.reason) }.orEmpty()
}
