package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.ExpenseDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.prepareExpense
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

/** Expenses the signed-in user participates in (newest first), plus expense writes. */
internal class ExpensesSource(private val firestore: FirebaseFirestore) : RealtimeCollection {

    private val _expenses = MutableStateFlow<List<Expense>>(emptyList())
    val expenses: StateFlow<List<Expense>> = _expenses.asStateFlow()

    override val name = ExpenseDto.COLLECTION

    override fun query(userId: String): Query =
        firestore.collection(ExpenseDto.COLLECTION).whereArrayContains(ExpenseDto.PARTICIPANT_IDS, userId)

    override fun onSnapshot(snapshot: QuerySnapshot) {
        _expenses.value = snapshot.documents.mapNotNull(ExpenseDto::fromSnapshot).sortedByDescending { it.timestamp }
    }

    fun clear() {
        _expenses.value = emptyList()
    }

    /** Validates and stamps [expense] for [creatorId], then creates it idempotently. */
    suspend fun add(expense: Expense, creatorId: String?): Result<Expense> = runCatching {
        val stamped = prepareExpense(expense, creatorId)
        firestore.collection(ExpenseDto.COLLECTION).document(stamped.id).createOnce(ExpenseDto.toMap(stamped))
        stamped
    }

    suspend fun delete(expenseId: String): Result<Unit> = runCatching {
        firestore.collection(ExpenseDto.COLLECTION).document(expenseId).delete().await()
    }
}
