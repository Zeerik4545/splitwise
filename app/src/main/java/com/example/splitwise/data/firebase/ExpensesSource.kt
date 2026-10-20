package com.example.splitwise.data.firebase

import com.example.splitwise.data.firebase.dto.ExpenseDto
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.financial.CurrencyUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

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

    suspend fun add(
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String?,
        notes: String
    ): Result<Expense> = runCatching {
        val validation = CurrencyUtils.validateSplits(amount, splits)
        require(validation.isSuccess) { validation.exceptionOrNull()?.message ?: "Invalid expense splits" }
        require(title.isNotBlank()) { "Expense title cannot be blank" }

        val newExpense = Expense(
            id = "exp_" + UUID.randomUUID().toString().take(8),
            groupId = groupId,
            title = title.trim(),
            totalAmount = CurrencyUtils.toDecimal(CurrencyUtils.toCents(amount)),
            paidById = paidById,
            splits = splits,
            category = category,
            timestamp = System.currentTimeMillis(),
            notes = notes
        )
        firestore.collection(ExpenseDto.COLLECTION).document(newExpense.id).set(ExpenseDto.toMap(newExpense)).await()
        newExpense
    }

    suspend fun delete(expenseId: String): Result<Unit> = runCatching {
        firestore.collection(ExpenseDto.COLLECTION).document(expenseId).delete().await()
    }
}
