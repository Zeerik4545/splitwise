package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.financial.CurrencyUtils
import kotlin.math.min

/**
 * Pure ledger calculations powered by integer minor-unit (cents) arithmetic
 * to guarantee zero penny loss and deterministic zero-sum ledger invariants.
 */
class LedgerCalculator {

    /**
     * Calculates net balances for the specified members in decimal currency.
     * Positive value indicates the member is owed money (creditor).
     * Negative value indicates the member owes money (debtor).
     */
    fun calculateBalances(
        memberIds: Collection<String>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        groupId: String? = null
    ): Map<String, Double> {
        val balancesCents = calculateBalancesInCents(memberIds, expenses, settlements, groupId)
        return balancesCents.mapValues { (_, cents) -> CurrencyUtils.toDecimal(cents) }
    }

    /**
     * Calculates net balances strictly in minor-unit integer cents (Long).
     */
    fun calculateBalancesInCents(
        memberIds: Collection<String>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        groupId: String? = null
    ): Map<String, Long> {
        val balances = linkedMapOf<String, Long>()
        memberIds.distinct().forEach { balances[it] = 0L }

        expenses.asSequence()
            .filter { groupId == null || it.groupId == groupId }
            .forEach { expense ->
                val paidCents = CurrencyUtils.toCents(expense.totalAmount)
                balances[expense.paidById] = balances.getOrDefault(expense.paidById, 0L) + paidCents
                expense.splits.forEach { split ->
                    val splitCents = CurrencyUtils.toCents(split.amount)
                    balances[split.memberId] = balances.getOrDefault(split.memberId, 0L) - splitCents
                }
            }

        settlements.asSequence()
            .filter { groupId == null || it.groupId == groupId }
            .forEach { settlement ->
                val settleCents = CurrencyUtils.toCents(settlement.amount)
                balances[settlement.fromMemberId] =
                    balances.getOrDefault(settlement.fromMemberId, 0L) + settleCents
                balances[settlement.toMemberId] =
                    balances.getOrDefault(settlement.toMemberId, 0L) - settleCents
            }

        return balances
    }

    /**
     * Simplifies debts among the group participants using exact minor-unit integer cents.
     */
    fun calculateSimplifiedDebts(
        memberIds: Collection<String>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        groupId: String? = null
    ): List<Debt> {
        data class BalanceItem(val memberId: String, var amountCents: Long)

        val balancesCents = calculateBalancesInCents(memberIds, expenses, settlements, groupId)
        val debtors = balancesCents
            .filterValues { it < 0L }
            .map { BalanceItem(it.key, -it.value) }
            .sortedWith(compareByDescending<BalanceItem> { it.amountCents }.thenBy { it.memberId })
            .toMutableList()
        val creditors = balancesCents
            .filterValues { it > 0L }
            .map { BalanceItem(it.key, it.value) }
            .sortedWith(compareByDescending<BalanceItem> { it.amountCents }.thenBy { it.memberId })
            .toMutableList()

        val debts = mutableListOf<Debt>()
        var debtorIndex = 0
        var creditorIndex = 0

        while (debtorIndex < debtors.size && creditorIndex < creditors.size) {
            val debtor = debtors[debtorIndex]
            val creditor = creditors[creditorIndex]
            val amountCents = min(debtor.amountCents, creditor.amountCents)

            if (amountCents > 0L) {
                debts += Debt(
                    fromMemberId = debtor.memberId,
                    toMemberId = creditor.memberId,
                    amount = CurrencyUtils.toDecimal(amountCents),
                    groupId = groupId
                )
            }

            debtor.amountCents -= amountCents
            creditor.amountCents -= amountCents
            if (debtor.amountCents <= 0L) debtorIndex++
            if (creditor.amountCents <= 0L) creditorIndex++
        }

        return debts
    }

    /**
     * Calculates the direct 1-on-1 balance between current user and a friend,
     * ignoring group expenses.
     */
    fun calculateDirectBalance(
        currentUserId: String,
        friendId: String,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): Double {
        var balanceCents = 0L

        expenses.asSequence()
            .filter { it.groupId.isNullOrEmpty() }
            .forEach { expense ->
                val userSplit = expense.splits.firstOrNull { it.memberId == currentUserId }
                val friendSplit = expense.splits.firstOrNull { it.memberId == friendId }
                val userShareCents = if (userSplit != null) CurrencyUtils.toCents(userSplit.amount) else 0L
                val friendShareCents = if (friendSplit != null) CurrencyUtils.toCents(friendSplit.amount) else 0L

                when (expense.paidById) {
                    currentUserId -> balanceCents += friendShareCents
                    friendId -> balanceCents -= userShareCents
                }
            }

        settlements.asSequence()
            .filter { it.groupId.isNullOrEmpty() }
            .forEach { settlement ->
                val settleCents = CurrencyUtils.toCents(settlement.amount)
                when {
                    settlement.fromMemberId == friendId && settlement.toMemberId == currentUserId ->
                        balanceCents -= settleCents
                    settlement.fromMemberId == currentUserId && settlement.toMemberId == friendId ->
                        balanceCents += settleCents
                }
            }

        return CurrencyUtils.toDecimal(balanceCents)
    }
}
