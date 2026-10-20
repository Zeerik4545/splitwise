package com.example.splitwise.ui.settlement

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.ui.format.Formatters
import java.util.Locale
import kotlinx.serialization.Serializable

// Pure record-payment composer state (JVM unit-tested). The screen renders it and forwards edits;
// the outstanding debt is always passed in fresh from the ledger.

/** The debt being settled: [fromId] owes [toId] in [currency]; [groupId] null = direct. */
@Serializable
data class DebtRef(val fromId: String, val toId: String, val currency: String, val groupId: String? = null) {
    val currencyCode: CurrencyCode get() = Currencies.fromCode(currency) ?: Currencies.default

    companion object {
        fun of(debt: Debt) = DebtRef(debt.fromMemberId, debt.toMemberId, debt.amount.currency.code, debt.groupId)
    }
}

/** The typed amount checked against the outstanding debt. */
sealed interface AmountCheck {
    data class Ok(val amount: Money) : AmountCheck
    data class Invalid(val reason: MoneyParseResult.Invalid.Reason) : AmountCheck
    /** Overpayment is blocked; [max] is the most that can be recorded. */
    data class OverMax(val max: Money) : AmountCheck
    data object NothingOwed : AmountCheck
}

/**
 * Everything the composer persists (rememberSerializable: rotation and process death). [settlementId]
 * is generated once per composer and is the idempotency key, so a retried save records one payment.
 */
@Serializable
data class PaymentDraft(
    val settlementId: String,
    val dateMillis: Long,
    val debt: DebtRef? = null,
    val amountText: String = "",
    val note: String = "",
    val reviewing: Boolean = false,
    /** Field errors show after the first Review attempt. */
    val showErrors: Boolean = false,
    /** The outstanding debt (minor units) the review was built on; the save re-checks it. */
    val reviewedOutstandingMinor: Long? = null,
    /** The debt changed between review and save, so the review was refreshed. */
    val debtChanged: Boolean = false,
    val saveError: String? = null,
) {
    fun checkAmount(outstanding: Money, locale: Locale): AmountCheck {
        val currency = debt?.currencyCode ?: return AmountCheck.NothingOwed
        if (!outstanding.isPositive) return AmountCheck.NothingOwed
        return when (val parsed = MoneyParser.parse(amountText, currency, locale)) {
            is MoneyParseResult.Invalid -> AmountCheck.Invalid(parsed.reason)
            is MoneyParseResult.Ok -> if (parsed.money > outstanding) AmountCheck.OverMax(outstanding) else AmountCheck.Ok(parsed.money)
        }
    }

    /** Picks the debt to settle; the amount defaults to all of it. */
    fun withDebt(debt: DebtRef, outstanding: Money, locale: Locale): PaymentDraft = copy(
        debt = debt,
        amountText = if (outstanding.isPositive) Formatters.plainAmount(outstanding, locale) else "",
        reviewing = false, showErrors = false, saveError = null,
    )

    /** Goes to the review step when the amount fits [outstanding]; otherwise shows the field errors. */
    fun review(outstanding: Money, locale: Locale): PaymentDraft =
        if (checkAmount(outstanding, locale) is AmountCheck.Ok) {
            copy(reviewing = true, showErrors = true, reviewedOutstandingMinor = outstanding.minorUnits, debtChanged = false, saveError = null)
        } else {
            copy(showErrors = true)
        }

    /**
     * Save-time re-validation: unchanged when the debt is what the review showed. Otherwise the review
     * is refreshed against the new [outstanding] (flagged with [debtChanged]), or, when the amount no
     * longer fits, the form comes back with the error.
     */
    fun revalidated(outstanding: Money, locale: Locale): PaymentDraft {
        if (outstanding.minorUnits == reviewedOutstandingMinor) return this
        return copy(
            reviewedOutstandingMinor = outstanding.minorUnits,
            debtChanged = true,
            reviewing = checkAmount(outstanding, locale) is AmountCheck.Ok,
            showErrors = true,
        )
    }

    /** The payment to record, or null while the amount doesn't fit. */
    fun settlement(outstanding: Money, locale: Locale): Settlement? {
        val d = debt ?: return null
        val amount = (checkAmount(outstanding, locale) as? AmountCheck.Ok)?.amount ?: return null
        return Settlement(
            id = settlementId,
            groupId = d.groupId,
            fromMemberId = d.fromId,
            toMemberId = d.toId,
            amount = amount,
            timestamp = dateMillis,
            note = note.trim(),
        )
    }

    companion object {
        fun start(settlementId: String, now: Long, debt: DebtRef?, outstanding: Money?, locale: Locale): PaymentDraft {
            val blank = PaymentDraft(settlementId = settlementId, dateMillis = now)
            return if (debt != null && outstanding != null) blank.withDebt(debt, outstanding, locale) else blank
        }
    }
}
