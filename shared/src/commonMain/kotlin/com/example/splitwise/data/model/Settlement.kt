package com.example.splitwise.data.model

import com.example.splitwise.domain.money.Money
import kotlin.time.Clock

/**
 * A recorded payment. [id] is client-generated and doubles as the idempotency key.
 * [timestamp] is the user-selected payment date; [createdBy] is filled in by the repository.
 *
 * M6: settlements are immutable. A correction is a linked reversal: a new settlement with
 * [reversalOf] = the original's id, the parties swapped and a [reason]
 * ([com.example.splitwise.domain.ledger.SettlementPolicy]).
 */
data class Settlement(
    val id: String,
    val groupId: String?,
    val fromMemberId: String,
    val toMemberId: String,
    val amount: Money,
    val timestamp: Long = Clock.System.now().toEpochMilliseconds(),
    val createdBy: String = "",
    val note: String = "",
    val reversalOf: String? = null,
    /** Why it was reversed; only set on a reversal. */
    val reason: String = ""
) {
    val isReversal: Boolean get() = reversalOf != null
}
