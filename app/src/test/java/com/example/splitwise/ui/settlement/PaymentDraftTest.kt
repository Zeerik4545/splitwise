package com.example.splitwise.ui.settlement

import com.example.splitwise.data.model.Debt
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The record-payment composer's state holder: defaults, overpayment, building the payment at save time. */
class PaymentDraftTest {

    private val locale = Locale.US
    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private val debt = DebtRef("me", "sarah", "USD", "g")
    private fun start(outstanding: Money = usd(3_012)) = PaymentDraft.start("pay-1", 1_000L, debt, outstanding, locale)

    @Test
    fun startsFromTheDebt_amountDefaultsToAllOfIt() {
        val draft = start()
        assertEquals("30.12", draft.amountText)
        assertEquals(AmountCheck.Ok(usd(3_012)), draft.checkAmount(usd(3_012), locale))
        assertEquals(DebtRef("a", "b", "PKR", null), DebtRef.of(Debt("a", "b", Money(5, Currencies.PKR))))
        // Manual entry: no debt yet, nothing to save.
        val manual = PaymentDraft.start("pay-2", 1_000L, null, null, locale)
        assertNull(manual.debt)
        assertEquals(AmountCheck.NothingOwed, manual.checkAmount(usd(100), locale))
    }

    @Test
    fun overpaymentIsBlocked_withTheMaximum_partialIsAllowed() {
        val over = start().copy(amountText = "30.13")
        assertEquals(AmountCheck.OverMax(usd(3_012)), over.checkAmount(usd(3_012), locale))
        assertNull(over.settlement(usd(3_012), locale))

        val settlement = start().copy(amountText = "25", note = "  lunch ").settlement(usd(3_012), locale)!!
        assertEquals("pay-1", settlement.id)
        assertEquals(usd(2_500), settlement.amount)
        assertEquals("me" to "sarah", settlement.fromMemberId to settlement.toMemberId)
        assertEquals("g", settlement.groupId)
        assertEquals(1_000L, settlement.timestamp)
        assertEquals("lunch", settlement.note)
    }

    @Test
    fun invalidAmountsAndSettledDebts() {
        assertEquals(AmountCheck.Invalid(MoneyParseResult.Invalid.Reason.EMPTY), start().copy(amountText = "").checkAmount(usd(100), locale))
        assertEquals(AmountCheck.Invalid(MoneyParseResult.Invalid.Reason.NOT_POSITIVE), start().copy(amountText = "0").checkAmount(usd(100), locale))
        assertEquals(AmountCheck.NothingOwed, start().checkAmount(usd(0), locale))
        assertEquals("", start(usd(0)).amountText)
    }

    @Test
    fun save_checksTheAmountAgainstTheDebtAsItIsNow() {
        val draft = start().copy(amountText = "25")
        assertEquals("the debt grew: still fits", usd(2_500), draft.settlement(usd(4_000), locale)?.amount)
        assertNull("the debt shrank below the amount", draft.settlement(usd(2_000), locale))
        assertEquals(AmountCheck.OverMax(usd(2_000)), draft.checkAmount(usd(2_000), locale))
    }
}
