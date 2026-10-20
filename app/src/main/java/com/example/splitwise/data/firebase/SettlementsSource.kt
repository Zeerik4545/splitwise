package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.SettlementDto
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.financial.CurrencyUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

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

    suspend fun add(fromMemberId: String, toMemberId: String, amount: Double, groupId: String?): Result<Settlement> = runCatching {
        require(amount > 0.0 && !amount.isNaN() && !amount.isInfinite()) { "Settlement amount must be greater than zero" }
        require(fromMemberId != toMemberId) { "Cannot settle up with oneself" }

        val newSettlement = Settlement(
            id = "settle_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            fromMemberId = fromMemberId,
            toMemberId = toMemberId,
            amount = CurrencyUtils.toDecimal(CurrencyUtils.toCents(amount)),
            timestamp = System.currentTimeMillis()
        )
        firestore.collection(SettlementDto.COLLECTION).document(newSettlement.id).set(SettlementDto.toMap(newSettlement)).await()
        newSettlement
    }
}
