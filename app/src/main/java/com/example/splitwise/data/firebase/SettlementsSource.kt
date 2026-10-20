package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.SettlementDto
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.prepareSettlement
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Settlements the signed-in user participates in (newest first), plus settlement writes. */
internal class SettlementsSource(private val firestore: FirebaseFirestore) : RealtimeCollection {

    private val _settlements = MutableStateFlow<List<Settlement>>(emptyList())
    val settlements: StateFlow<List<Settlement>> = _settlements.asStateFlow()

    override val name = SettlementDto.COLLECTION

    override fun query(userId: String): Query =
        firestore.collection(SettlementDto.COLLECTION).whereArrayContains(SettlementDto.PARTICIPANT_IDS, userId)

    override fun onSnapshot(snapshot: QuerySnapshot) {
        _settlements.value = snapshot.documents.mapNotNull(SettlementDto::fromSnapshot).sortedByDescending { it.timestamp }
    }

    fun clear() {
        _settlements.value = emptyList()
    }

    /** Validates and stamps [settlement] for [creatorId], then creates it idempotently. */
    suspend fun add(settlement: Settlement, creatorId: String?): Result<Settlement> = runCatching {
        val stamped = prepareSettlement(settlement, creatorId)
        firestore.collection(SettlementDto.COLLECTION).document(stamped.id).createOnce(SettlementDto.toMap(stamped))
        stamped
    }
}
