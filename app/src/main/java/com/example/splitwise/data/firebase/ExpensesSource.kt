package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.ExpenseDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.prepareExpense
import com.example.splitwise.domain.ledger.MembershipPolicy
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/**
 * Expenses the signed-in user participates in, plus every expense of each group they belong to
 * (group ledger visibility), merged by id, newest first. Also expense writes.
 */
internal class ExpensesSource(private val firestore: FirebaseFirestore) {

    private val results = MergedResults(Expense::id, compareByDescending { it.timestamp })
    val expenses: StateFlow<List<Expense>> = results.items

    private val collection get() = firestore.collection(ExpenseDto.COLLECTION)

    fun liveQueries(userId: String, groupIds: Collection<String>): List<LiveQuery> =
        listOf(live(ExpenseDto.COLLECTION, collection.whereArrayContains(ExpenseDto.PARTICIPANT_IDS, userId))) +
            groupIds.map { live("${ExpenseDto.COLLECTION}/group/$it", collection.whereEqualTo(ExpenseDto.GROUP_ID, it), dropOnDenied = true) }

    private fun live(key: String, query: Query, dropOnDenied: Boolean = false) =
        LiveQuery(key, query, dropOnDenied, onRemoved = { results.remove(key) }) { snapshot ->
            results.put(key, snapshot.documents.mapNotNull(ExpenseDto::fromSnapshot))
        }

    fun clear() = results.clear()

    /**
     * Validates and stamps [expense] for [creatorId] (a group expense may only involve the group's
     * members and guests; [findGroup] resolves the group), then creates it idempotently.
     */
    suspend fun add(expense: Expense, creatorId: String?, findGroup: suspend (String) -> Group): Result<Expense> = runCatching {
        val stamped = prepareExpense(expense, creatorId)
        stamped.groupId?.let { MembershipPolicy.requireGroupParticipants(stamped, findGroup(it)) }
        collection.document(stamped.id).createOnce(ExpenseDto.toMap(stamped))
        stamped
    }

    suspend fun delete(expenseId: String): Result<Unit> = runCatching {
        collection.document(expenseId).delete().await()
    }
}
