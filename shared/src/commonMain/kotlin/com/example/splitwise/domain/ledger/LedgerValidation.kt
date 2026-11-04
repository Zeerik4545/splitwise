package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money

/**
 * Domain invariants for ledger writes (docs/FIRESTORE_SCHEMA.md). Runs before every write and on
 * every document read back from storage. Each check throws [IllegalArgumentException] with a
 * message that can be shown to the user.
 */
object LedgerValidation {
    const val MAX_NAME_LENGTH = 100
    const val MAX_TITLE_LENGTH = 100
    const val MAX_NOTES_LENGTH = 1000
    const val MAX_SPLITS = 100
    const val MAX_GROUP_MEMBERS = 50
    private const val MAX_ID_LENGTH = 128

    fun requireValid(group: Group, creatorId: String) {
        requireId(group.id, "Group id")
        require(group.name.isNotBlank()) { "Group name cannot be blank" }
        require(group.name.length <= MAX_NAME_LENGTH) { "Group name must be at most $MAX_NAME_LENGTH characters" }
        requireSupported(Money.zero(group.currency))
        require(creatorId in group.memberIds) { "The group creator must be a member" }
        require(group.memberIds.size <= MAX_GROUP_MEMBERS) { "A group can have at most $MAX_GROUP_MEMBERS members" }
    }

    fun requireValid(expense: Expense, creatorId: String) {
        requireValidContent(expense)
        require(creatorId in expense.participantIds) {
            "You can only record expenses you paid for or are part of"
        }
    }

    /** Everything except who may record it: used for edits, which [ExpensePolicy] authorizes separately. */
    fun requireValidContent(expense: Expense) {
        requireId(expense.id, "Expense id")
        require(expense.title.isNotBlank()) { "Expense title cannot be blank" }
        require(expense.title.length <= MAX_TITLE_LENGTH) { "Title must be at most $MAX_TITLE_LENGTH characters" }
        require(expense.notes.length <= MAX_NOTES_LENGTH) { "Notes must be at most $MAX_NOTES_LENGTH characters" }
        requireAmount(expense.total, "Expense total")
        requireId(expense.paidById, "Payer")
        require(expense.splits.isNotEmpty()) { "Expense must have at least one split participant" }
        require(expense.splits.size <= MAX_SPLITS) { "An expense can be split between at most $MAX_SPLITS people" }
        require(expense.splits.map { it.memberId }.toSet().size == expense.splits.size) { "Each person can appear only once in a split" }
        var sum = Money.zero(expense.total.currency)
        for (split in expense.splits) {
            requireId(split.memberId, "Split member")
            require(split.amount.currency == expense.total.currency) { "All splits must be in ${expense.total.currency}" }
            require(!split.amount.isNegative) { "Split amounts cannot be negative" }
            sum += split.amount
        }
        require(sum == expense.total) {
            "Splits add up to ${sum.minorUnits} but the total is ${expense.total.minorUnits} (minor units of ${expense.total.currency})"
        }
    }

    fun requireValid(settlement: Settlement, creatorId: String) {
        requireId(settlement.id, "Settlement id")
        requireId(settlement.fromMemberId, "Payer")
        requireId(settlement.toMemberId, "Recipient")
        require(settlement.fromMemberId != settlement.toMemberId) { "Cannot settle up with oneself" }
        requireAmount(settlement.amount, "Settlement amount")
        require(creatorId == settlement.fromMemberId || creatorId == settlement.toMemberId) {
            "You can only record payments you sent or received"
        }
        // M6: note, and the reversal link + reason (docs/FIRESTORE_SCHEMA.md "M6 additions").
        require(settlement.note.length <= SettlementPolicy.MAX_NOTE_LENGTH) { "Keep the note under ${SettlementPolicy.MAX_NOTE_LENGTH} characters" }
        val original = settlement.reversalOf
        if (original == null) {
            require(settlement.reason.isEmpty()) { "Only a reversal has a reason" }
            require(!SettlementPolicy.isReversalId(settlement.id)) { "Settlement id is reserved for reversals" }
        } else {
            require(settlement.id == SettlementPolicy.reversalId(original)) { "A reversal's id must be reversal__<original id>" }
            require(settlement.reason.isNotBlank()) { "Say briefly why you're reversing this payment" }
            require(settlement.reason.length <= SettlementPolicy.MAX_REASON_LENGTH) { "Keep the reason under ${SettlementPolicy.MAX_REASON_LENGTH} characters" }
        }
    }

    private fun requireId(id: String, label: String) =
        require(id.isNotEmpty() && id.length <= MAX_ID_LENGTH) { "$label is missing or too long" }

    private fun requireSupported(money: Money) =
        require(money.currency in Currencies.supported) { "Unsupported currency: ${money.currency}" }

    private fun requireAmount(money: Money, label: String) {
        requireSupported(money)
        require(money.isPositive) { "$label must be greater than zero" }
        require(money.minorUnits <= Money.MAX_MINOR_UNITS) { "$label is too large" }
    }
}
