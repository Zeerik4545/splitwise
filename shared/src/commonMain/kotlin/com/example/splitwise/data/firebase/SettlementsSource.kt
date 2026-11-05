package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.SettlementDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.prepareReversal
import com.example.splitwise.data.prepareSettlement
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import dev.gitlive.firebase.firestore.FirebaseFirestore
import dev.gitlive.firebase.firestore.Query
import kotlinx.coroutines.flow.StateFlow

/**
 * Settlements the signed-in user participates in, plus every settlement of each group they belong
 * to, merged by id, newest first. Also settlement writes.
 */
internal class SettlementsSource(private val firestore: FirebaseFirestore, private val writes: PendingWrites) {

    private val results = MergedResults(Settlement::id, compareByDescending { it.timestamp })
    val settlements: StateFlow<List<Settlement>> = results.items

    private val collection get() = firestore.collection(SettlementDto.COLLECTION)

    fun liveQueries(userId: String, groupIds: Collection<String>): List<LiveQuery> =
        listOf(live(SettlementDto.COLLECTION, collection.where { SettlementDto.PARTICIPANT_IDS contains userId })) +
            groupIds.map { live("${SettlementDto.COLLECTION}/group/$it", collection.where { SettlementDto.GROUP_ID equalTo it }, dropOnDenied = true) }

    private fun live(key: String, query: Query, dropOnDenied: Boolean = false) =
        LiveQuery(key, query, dropOnDenied, onRemoved = { results.remove(key) }) { snapshot ->
            results.put(key, snapshot.documents.mapNotNull(SettlementDto::fromSnapshot))
        }

    fun clear() = results.clear()

    /**
     * Validates and stamps [settlement] for [creatorId] (overpayment checked against [expenses] and
     * the synced settlements), then creates it idempotently.
     */
    suspend fun add(settlement: Settlement, creatorId: String?, expenses: List<Expense>): Result<Settlement> = runCatching {
        val stamped = prepareSettlement(settlement, creatorId, expenses, settlements.value)
        create(stamped)
        stamped
    }

    /** The one write path for payments and reversals (M8 swaps in its queued createOnce here). */
    // M8: offline creates return Pending instead of waiting for the server; payments and reversals share this path.
    private suspend fun create(settlement: Settlement) =
        collection.document(settlement.id)
            .createOnce(SettlementDto.toMap(settlement), writes, QueuedWrite(QueuedWrite.Kind.SETTLEMENT, settlement.id))

    /**
     * M6: creates the linked reversal `reversal__{settlementId}`. Settlements are never updated or
     * deleted; the deterministic id lets the rules allow exactly one reversal per payment.
     */
    suspend fun reverse(settlementId: String, reason: String, userId: String?): Result<Settlement> = runCatching {
        // Validated against the synced settlements (no server read); the rules re-check against the original.
        val reversal = prepareReversal(settlementId, reason, userId, settlements.value)
        create(reversal)
        reversal
    }
}
