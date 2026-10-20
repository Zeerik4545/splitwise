package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Settlement
import com.google.firebase.firestore.DocumentSnapshot

/** `settlements/{settlementId}` (schema v1) <-> [Settlement]. */
internal object SettlementDto {
    const val COLLECTION = "settlements"
    const val PARTICIPANT_IDS = "participantIds"

    private const val ID = "id"
    private const val GROUP_ID = "groupId"
    private const val FROM_MEMBER_ID = "fromMemberId"
    private const val TO_MEMBER_ID = "toMemberId"
    private const val AMOUNT = "amount"
    private const val TIMESTAMP = "timestamp"

    fun fromSnapshot(doc: DocumentSnapshot): Settlement? = doc.mapOrSkip(COLLECTION, ::fromMap)

    /** Null when either member ID is missing or a field has the wrong type. Direct settlements read back with groupId "". */
    fun fromMap(docId: String, data: Map<String, Any?>): Settlement? = try {
        val from = data.string(FROM_MEMBER_ID)
        val to = data.string(TO_MEMBER_ID)
        if (from == null || to == null) null else Settlement(
            id = data.string(ID) ?: docId,
            groupId = data.string(GROUP_ID),
            fromMemberId = from,
            toMemberId = to,
            amount = data.double(AMOUNT) ?: 0.0,
            timestamp = data.long(TIMESTAMP) ?: System.currentTimeMillis()
        )
    } catch (e: Exception) {
        null
    }

    fun toMap(settlement: Settlement): Map<String, Any?> = mapOf(
        ID to settlement.id,
        GROUP_ID to (settlement.groupId ?: ""),
        FROM_MEMBER_ID to settlement.fromMemberId,
        TO_MEMBER_ID to settlement.toMemberId,
        PARTICIPANT_IDS to listOf(settlement.fromMemberId, settlement.toMemberId).distinct(),
        AMOUNT to settlement.amount,
        TIMESTAMP to settlement.timestamp
    )
}
