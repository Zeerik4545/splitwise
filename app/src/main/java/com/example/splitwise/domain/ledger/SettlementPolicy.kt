package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money

/**
 * Settle-up rules (docs/PLAN.md §1 "Overpayment", "Settlement correction"; schema "M6 additions").
 * Checks throw [IllegalArgumentException] with a message that can be shown to the user.
 */
object SettlementPolicy {
    const val MAX_NOTE_LENGTH = 500
    const val MAX_REASON_LENGTH = 200
    private const val REVERSAL_PREFIX = "reversal__"

    /** Deterministic, so a payment can only ever be reversed once (the rules deny a second create). */
    fun reversalId(originalId: String): String = REVERSAL_PREFIX + originalId

    fun isReversalId(id: String): Boolean = id.startsWith(REVERSAL_PREFIX)

    /**
     * What [fromId] still owes [toId] in [currency] within one context, or zero: in a group, the
     * simplified group debt (what the group's debt rows show); direct ([groupId] null), the pairwise
     * direct balance. This is the most a payment from [fromId] to [toId] may be.
     */
    fun outstanding(
        fromId: String,
        toId: String,
        currency: CurrencyCode,
        groupId: String?,
        expenses: List<Expense>,
        settlements: List<Settlement>,
    ): Money {
        val zero = Money.zero(currency)
        val calculator = LedgerCalculator()
        return if (groupId != null) {
            calculator.simplifiedDebts(expenses.filter { it.groupId == groupId }, settlements.filter { it.groupId == groupId }, groupId)
                .firstOrNull { it.fromMemberId == fromId && it.toMemberId == toId && it.amount.currency == currency }
                ?.amount ?: zero
        } else {
            calculator.directBalance(toId, fromId, expenses, settlements)
                .firstOrNull { it.currency == currency && it.isPositive } ?: zero
        }
    }

    /** Direct (non-group) debts between [userId] and each person they share direct expenses or payments with. */
    fun directDebts(userId: String, expenses: List<Expense>, settlements: List<Settlement>): List<Debt> {
        val others = (expenses.filter { it.groupId == null }.flatMap { it.participantIds } +
            settlements.filter { it.groupId == null }.flatMap { listOf(it.fromMemberId, it.toMemberId) })
            .filter { it != userId }.distinct().sorted()
        return others.flatMap { other ->
            LedgerCalculator().directBalance(userId, other, expenses, settlements).map { balance ->
                if (balance.isPositive) Debt(other, userId, balance) else Debt(userId, other, -balance)
            }
        }
    }

    /**
     * Overpayment is blocked: [settlement] must be at most what its payer owes its recipient in its
     * context. A retry of the same id ignores the stored copy of itself, so it stays idempotent.
     */
    fun requireWithinDebt(settlement: Settlement, expenses: List<Expense>, settlements: List<Settlement>) {
        val max = outstanding(
            settlement.fromMemberId, settlement.toMemberId, settlement.amount.currency, settlement.groupId,
            expenses, settlements.filterNot { it.id == settlement.id },
        )
        require(max.isPositive) { "There's nothing to settle between these two people here" }
        require(settlement.amount <= max) { "A payment can't be more than the outstanding debt" }
    }

    /**
     * "Settle up with [personId]" everywhere: one payment per debt between [userId] and them in [debts] (each group's
     * simplified debt and the direct one, per currency), in the debt's direction and for its full amount, dated [now].
     * Recorded, they zero every context; the cash that changes hands is the per-currency net ([personBalance]).
     * Opposite debts in two groups give opposite payments, which is right for the books: each ledger closes on its own.
     */
    fun settleAllWith(
        userId: String,
        personId: String,
        debts: List<Debt>,
        now: Long,
        idFactory: () -> String,
        note: String = "",
    ): List<Settlement> =
        debts.filter { setOf(it.fromMemberId, it.toMemberId) == setOf(userId, personId) && it.amount.isPositive }
            .map { Settlement(idFactory(), it.groupId, it.fromMemberId, it.toMemberId, it.amount, timestamp = now, note = note.trim()) }

    /** How far back a payment someone else recorded still asks its recipient to confirm it. */
    const val CHECK_WINDOW_MS = 30L * 24 * 60 * 60 * 1000

    /**
     * Payments [userId] received that the payer recorded, still standing and dated within [CHECK_WINDOW_MS]
     * of [now], minus the ones already [confirmed]: the recipient confirms each ("Looks right") or reverses
     * it ("Not received"), so a wrong record never stands unseen. A payment the recipient recorded needs no
     * check: saying you were paid is against your own interest.
     */
    fun toConfirm(userId: String, settlements: List<Settlement>, confirmed: Set<String>, now: Long): List<Settlement> {
        val reversed = settlements.mapNotNullTo(HashSet()) { it.reversalOf }
        return settlements.filter {
            it.toMemberId == userId && it.createdBy != userId && !it.isReversal &&
                it.id !in reversed && it.id !in confirmed && now - it.timestamp <= CHECK_WINDOW_MS
        }
    }

    /** Payer or recipient of an original (non-reversal) payment that isn't reversed yet. */
    fun canReverse(settlement: Settlement, userId: String, settlements: List<Settlement>): Boolean =
        !settlement.isReversal &&
            userId in setOf(settlement.fromMemberId, settlement.toMemberId) &&
            settlements.none { it.id == reversalId(settlement.id) }

    /**
     * The reversal of [original]: a new payment the other way round with the same amount, currency
     * and context, dated [now], linked by [Settlement.reversalOf]. Netted against the original it
     * restores the balances from before; the original itself is never changed.
     */
    fun reversal(original: Settlement, userId: String, reason: String, settlements: List<Settlement>, now: Long): Settlement {
        require(!original.isReversal) { "A reversal can't be reversed; record a new payment instead" }
        require(userId == original.fromMemberId || userId == original.toMemberId) {
            "Only the people in this payment can reverse it"
        }
        require(settlements.none { it.id == reversalId(original.id) }) { "This payment was already reversed" }
        val clean = reason.trim()
        require(clean.isNotEmpty()) { "Say briefly why you're reversing this payment" }
        require(clean.length <= MAX_REASON_LENGTH) { "Keep the reason under $MAX_REASON_LENGTH characters" }
        return Settlement(
            id = reversalId(original.id),
            groupId = original.groupId,
            fromMemberId = original.toMemberId,
            toMemberId = original.fromMemberId,
            amount = original.amount,
            timestamp = now,
            createdBy = userId,
            reversalOf = original.id,
            reason = clean,
        )
    }
}
