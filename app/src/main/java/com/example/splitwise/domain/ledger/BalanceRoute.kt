package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money

/** One stop on a balance route: how a single expense or payment moved [userId]'s net position. */
data class RouteStop(
    val id: String,
    val groupId: String?,
    /** Expense title; null for a payment (the UI names the parties). */
    val title: String?,
    val settlement: Settlement?,
    /** Positive = the user is owed more (or owes less) after this stop. */
    val delta: Money,
    val timestamp: Long,
)

/**
 * The stops that moved [userId]'s balance in [currency], oldest first, last [limit] only.
 * Expense: what the user paid minus their share. Payment: + when the user paid, − when they were paid.
 * Stops that don't move the balance are skipped. Deleted expenses must already be filtered out.
 */
fun balanceRoute(
    expenses: List<Expense>,
    settlements: List<Settlement>,
    userId: String,
    currency: CurrencyCode,
    limit: Int = Int.MAX_VALUE,
): List<RouteStop> {
    val zero = Money.zero(currency)
    val fromExpenses = expenses.asSequence().filter { it.total.currency == currency }.map { e ->
        val paid = if (e.paidById == userId) e.total else zero
        val share = e.splits.firstOrNull { it.memberId == userId }?.amount ?: zero
        RouteStop(e.id, e.groupId, e.title, null, paid - share, e.timestamp)
    }
    val fromPayments = settlements.asSequence().filter { it.amount.currency == currency }.mapNotNull { s ->
        val delta = when (userId) {
            s.fromMemberId -> s.amount
            s.toMemberId -> -s.amount
            else -> return@mapNotNull null
        }
        RouteStop(s.id, s.groupId, null, s, delta, s.timestamp)
    }
    return (fromExpenses + fromPayments)
        .filter { !it.delta.isZero }
        .sortedWith(compareBy({ it.timestamp }, { it.id }))
        .toList()
        .takeLast(limit)
}
