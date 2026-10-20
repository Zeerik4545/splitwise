package com.example.splitwise.ui.settlement

import com.example.splitwise.data.model.Debt
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The record-payment composer's state holder: defaults, overpayment, review, save-time re-validation. */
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
        val blocked = over.review(usd(3_012), locale)
        assertFalse(blocked.reviewing)
        assertTrue(blocked.showErrors)
        assertNull(over.settlement(usd(3_012), locale))

        val partial = start().copy(amountText = "25").review(usd(3_012), locale)
        assertTrue(partial.reviewing)
        assertEquals(3_012L, partial.reviewedOutstandingMinor)
        val settlement = partial.copy(note = "  lunch ").settlement(usd(3_012), locale)!!
        assertEquals("pay-1", settlement.id)
        assertEquals(usd(2_500), settlement.amount)
        assertEquals("me" to "sarah", settlement.fromMemberId to settlement.toMemberId)
        assertEquals("g", settlement.groupId)
        assertEquals(1_000L, settlement.timestamp)
        assertEquals("lunch", settlement.note)
        assertEquals(usd(512), usd(3_012) - settlement.amount) // "remaining after this"
    }

    @Test
    fun invalidAmountsAndSettledDebts() {
        assertEquals(AmountCheck.Invalid(MoneyParseResult.Invalid.Reason.EMPTY), start().copy(amountText = "").checkAmount(usd(100), locale))
        assertEquals(AmountCheck.Invalid(MoneyParseResult.Invalid.Reason.NOT_POSITIVE), start().copy(amountText = "0").checkAmount(usd(100), locale))
        assertEquals(AmountCheck.NothingOwed, start().checkAmount(usd(0), locale))
        assertEquals("", start(usd(0)).amountText)
    }

    @Test
    fun saveTimeRevalidation_refreshesTheReviewWhenTheDebtChanged() {
        val reviewed = start().copy(amountText = "25").review(usd(3_012), locale)
        assertSame("unchanged debt: save goes ahead", reviewed, reviewed.revalidated(usd(3_012), locale))

        val grew = reviewed.revalidated(usd(4_000), locale)
        assertTrue(grew.reviewing)
        assertTrue(grew.debtChanged)
        assertEquals(4_000L, grew.reviewedOutstandingMinor)
        assertSame(grew, grew.revalidated(usd(4_000), locale))

        val shrank = reviewed.revalidated(usd(2_000), locale)
        assertFalse("amount no longer fits: back to the form", shrank.reviewing)
        assertTrue(shrank.debtChanged)
        assertEquals(AmountCheck.OverMax(usd(2_000)), shrank.checkAmount(usd(2_000), locale))
    }
}
