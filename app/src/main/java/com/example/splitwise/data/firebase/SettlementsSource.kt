package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.SettlementDto
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.prepareSettlement
import com.example.splitwise.data.sync.PendingWrites
import com.example.splitwise.data.sync.QueuedWrite
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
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
        listOf(live(SettlementDto.COLLECTION, collection.whereArrayContains(SettlementDto.PARTICIPANT_IDS, userId))) +
            groupIds.map { live("${SettlementDto.COLLECTION}/group/$it", collection.whereEqualTo(SettlementDto.GROUP_ID, it), dropOnDenied = true) }

    private fun live(key: String, query: Query, dropOnDenied: Boolean = false) =
        LiveQuery(key, query, dropOnDenied, onRemoved = { results.remove(key) }) { snapshot ->
            results.put(key, snapshot.documents.mapNotNull(SettlementDto::fromSnapshot))
        }

    fun clear() = results.clear()

    /** Validates and stamps [settlement] for [creatorId], then creates it idempotently. */
    suspend fun add(settlement: Settlement, creatorId: String?): Result<Settlement> = runCatching {
        val stamped = prepareSettlement(settlement, creatorId)
        collection.document(stamped.id).createOnce(SettlementDto.toMap(stamped), writes, QueuedWrite(QueuedWrite.Kind.SETTLEMENT, stamped.id))
        stamped
    }
}
