package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.domain.money.Money

/** Where the user and a person stand in one context: a group ([groupId]) or direct (null). Positive = they owe the user. */
data class ContextBalance(val groupId: String?, val amount: Money)

/**
 * The user's balance with one person in one currency: the [net] across every context (positive = they owe the
 * user) and the [contexts] that make it up. [net] can be zero while [contexts] isn't: owed in one group, owing in
 * another. Settling still takes one payment per context ([SettlementPolicy.settleAllWith]).
 */
data class PersonBalance(val net: Money, val contexts: List<ContextBalance>)

/**
 * The user's balance with [personId], one [PersonBalance] per currency (by code); empty = settled up everywhere.
 * Currencies are never added together.
 *
 * [debts] are the user's per-context debts (SplitwiseUiState.overallDebts): each group's simplified debts plus the
 * direct pairwise ones. Groups simplify, so in a group "what I owe X" is X's share of the simplified debts, not the
 * sum of the expenses we shared there (X may be paid back through someone else, or not at all by me). That's what the
 * group screen shows and what a payment in that group may settle ([SettlementPolicy.outstanding]).
 */
fun personBalance(userId: String, personId: String, debts: List<Debt>): List<PersonBalance> =
    debts.mapNotNull { debt ->
        when {
            debt.fromMemberId == personId && debt.toMemberId == userId -> ContextBalance(debt.groupId, debt.amount)
            debt.fromMemberId == userId && debt.toMemberId == personId -> ContextBalance(debt.groupId, -debt.amount)
            else -> null
        }
    }
        .groupBy { it.amount.currency }
        .toSortedMap(compareBy { it.code })
        .map { (currency, contexts) -> PersonBalance(contexts.fold(Money.zero(currency)) { sum, c -> sum + c.amount }, contexts) }
