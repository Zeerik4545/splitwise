package com.example.splitwise.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExpenseCategory(val displayName: String) {
    FOOD_AND_DRINKS("Food & Drinks"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    ENTERTAINMENT("Entertainment"),
    RENT_AND_UTILITIES("Rent & Utilities"),
    SHOPPING("Shopping"),
    OTHER("General")
}

@Serializable
enum class SplitType {
    EQUAL,
    EXACT
}

@Serializable
data class Split(
    val memberId: String,
    val amount: Double
)

@Serializable
data class Expense(
    val id: String,
    val groupId: String?,
    val title: String,
    val totalAmount: Double,
    val paidById: String,
    val splits: List<Split>,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)
