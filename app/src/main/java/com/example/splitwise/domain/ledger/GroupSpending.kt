package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money

/** One person's part in a group's expenses, in one currency. */
data class MemberSpending(
    val memberId: String,
    /** What they paid for. */
    val paid: Money,
    /** Their share of the expenses: what they spent. */
    val spent: Money,
    /** Where they stand after payments too ([LedgerCalculator.balances]): positive = owed, negative = owes. */
    val net: Money,
)

/** A group's spending in one currency: the [total] of its expenses and each person, biggest share first. */
data class GroupSpending(val total: Money, val members: List<MemberSpending>)

/**
 * Who spent how much in a group, one [GroupSpending] per currency: the group's own [currency] first (with every one
 * of [memberIds], even at zero), then any other currency its records hold, by code, with whoever took part in it.
 * Currencies are never added together. Deleted expenses don't count.
 */
fun groupSpending(
    expenses: List<Expense>,
    settlements: List<Settlement>,
    currency: CurrencyCode,
    memberIds: List<String>,
): List<GroupSpending> {
    val live = expenses.filterNot { it.deleted }
    val balances = LedgerCalculator().balances(live, settlements)
    return (listOf(currency) + (balances.keys - currency).sortedBy { it.code }).map { c ->
        val zero = Money.zero(c)
        val inCurrency = live.filter { it.total.currency == c }
        val paid = inCurrency.groupingBy { it.paidById }.fold(zero) { sum, e -> sum + e.total }
        val spent = inCurrency.flatMap { it.splits }.groupingBy { it.memberId }.fold(zero) { sum, s -> sum + s.amount }
        val net = balances[c].orEmpty()
        val ids = (memberIds.takeIf { c == currency }.orEmpty() + net.keys).distinct()
        GroupSpending(
            total = inCurrency.fold(zero) { sum, e -> sum + e.total },
            members = ids.map { MemberSpending(it, paid[it] ?: zero, spent[it] ?: zero, net[it] ?: zero) }
                .sortedWith(compareByDescending<MemberSpending> { it.spent }.thenBy { it.memberId }),
        )
    }
}
