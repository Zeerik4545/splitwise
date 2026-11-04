package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money
import kotlin.math.min

/**
 * Net balances per currency: currency → memberId → net amount. Positive = the member is owed
 * money (creditor), negative = the member owes (debtor). Currencies are never combined.
 */
typealias Balances = Map<CurrencyCode, Map<String, Money>>

/**
 * Pure ledger math on [Money]. Every currency is its own closed ledger that sums to zero; amounts
 * of different currencies are never added, netted or simplified against each other ([Money]
 * throws on a mismatch, e.g. an expense whose splits aren't in the total's currency).
 * Results are ordered by currency code, so they are deterministic.
 */
class LedgerCalculator {

    fun balances(allExpenses: List<Expense>, settlements: List<Settlement>): Balances {
        val expenses = allExpenses.filterNot { it.deleted } // soft-deleted expenses never count
        val out = mutableMapOf<CurrencyCode, MutableMap<String, Money>>()
        fun add(memberId: String, amount: Money) {
            val ledger = out.getOrPut(amount.currency) { linkedMapOf() }
            ledger[memberId] = ledger[memberId]?.plus(amount) ?: amount
        }
        for (e in expenses) {
            add(e.paidById, e.total)
            for (s in e.splits) add(s.memberId, Money.zero(e.total.currency) - s.amount)
        }
        for (s in settlements) {
            add(s.fromMemberId, s.amount)
            add(s.toMemberId, -s.amount)
        }
        return out.entries.sortedBy { it.key.code }.associate { it.key to it.value }
    }

    /**
     * Greedy debt simplification, per currency: largest debtor pays largest creditor (ties by
     * memberId) until everyone in that currency is settled. Debts carry [groupId].
     */
    fun simplifiedDebts(expenses: List<Expense>, settlements: List<Settlement>, groupId: String? = null): List<Debt> =
        balances(expenses, settlements).flatMap { (currency, ledger) -> simplify(currency, ledger, groupId) }

    private fun simplify(currency: CurrencyCode, ledger: Map<String, Money>, groupId: String?): List<Debt> {
        class Item(val memberId: String, var minor: Long)
        val order = compareByDescending<Item> { it.minor }.thenBy { it.memberId }
        val debtors = ledger.filterValues { it.isNegative }.map { Item(it.key, -it.value.minorUnits) }.sortedWith(order)
        val creditors = ledger.filterValues { it.isPositive }.map { Item(it.key, it.value.minorUnits) }.sortedWith(order)

        val debts = mutableListOf<Debt>()
        var d = 0
        var c = 0
        while (d < debtors.size && c < creditors.size) {
            val debtor = debtors[d]
            val creditor = creditors[c]
            val amount = min(debtor.minor, creditor.minor)
            if (amount > 0L) debts += Debt(debtor.memberId, creditor.memberId, Money(amount, currency), groupId)
            debtor.minor -= amount
            creditor.minor -= amount
            if (debtor.minor == 0L) d++
            if (creditor.minor == 0L) c++
        }
        return debts
    }

    /**
     * Direct (non-group) balance between [currentUserId] and [friendId], one non-zero [Money] per
     * currency, ordered by currency code. Positive = the friend owes the current user.
     */
    fun directBalance(
        currentUserId: String,
        friendId: String,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): List<Money> {
        val out = mutableMapOf<CurrencyCode, Money>()
        fun add(amount: Money) {
            out[amount.currency] = out[amount.currency]?.plus(amount) ?: amount
        }
        for (e in expenses) {
            if (!e.groupId.isNullOrEmpty() || e.deleted) continue
            val zero = Money.zero(e.total.currency)
            val share = { id: String -> e.splits.firstOrNull { it.memberId == id }?.amount ?: zero }
            when (e.paidById) {
                currentUserId -> add(share(friendId))
                friendId -> add(-share(currentUserId))
            }
        }
        for (s in settlements) {
            if (!s.groupId.isNullOrEmpty()) continue
            when {
                s.fromMemberId == friendId && s.toMemberId == currentUserId -> add(-s.amount)
                s.fromMemberId == currentUserId && s.toMemberId == friendId -> add(s.amount)
            }
        }
        return out.values.filterNot { it.isZero }.sortedBy { it.currency.code }
    }
}
