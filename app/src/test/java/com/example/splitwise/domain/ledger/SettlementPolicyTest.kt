package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** M6: overpayment, partial payments, linked reversals, and the ledger with reversals. */
class SettlementPolicyTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)
    private val ledger = LedgerCalculator()

    // Group "g": me paid 90 for me/sarah/david → sarah and david owe me 30 each. Direct: sarah owes me 7.
    private val expenses = listOf(
        Expense("e1", "g", "Dinner", usd(9_000), "me", listOf(Split("me", usd(3_000)), Split("sarah", usd(3_000)), Split("david", usd(3_000)))),
        Expense("e2", null, "Coffee", usd(1_400), "me", listOf(Split("me", usd(700)), Split("sarah", usd(700)))),
        Expense("e3", null, "Chai", pkr(50_000), "sarah", listOf(Split("me", pkr(50_000)))),
    )

    private fun pay(id: String, from: String, to: String, amount: Money, group: String? = "g") = Settlement(id, group, from, to, amount, createdBy = from)

    @Test
    fun outstanding_isTheGroupDebtOrTheDirectBalance_perCurrency() {
        assertEquals(usd(3_000), SettlementPolicy.outstanding("sarah", "me", Currencies.USD, "g", expenses, emptyList()))
        assertEquals(usd(700), SettlementPolicy.outstanding("sarah", "me", Currencies.USD, null, expenses, emptyList()))
        assertEquals(pkr(50_000), SettlementPolicy.outstanding("me", "sarah", Currencies.PKR, null, expenses, emptyList()))
        // Wrong direction, wrong currency, unrelated people: nothing owed.
        assertTrue(SettlementPolicy.outstanding("me", "sarah", Currencies.USD, "g", expenses, emptyList()).isZero)
        assertTrue(SettlementPolicy.outstanding("sarah", "me", Currencies.EUR, "g", expenses, emptyList()).isZero)
        assertTrue(SettlementPolicy.outstanding("sarah", "david", Currencies.USD, "g", expenses, emptyList()).isZero)
        // A partial payment leaves the rest.
        val partial = listOf(pay("s1", "sarah", "me", usd(1_000)))
        assertEquals(usd(2_000), SettlementPolicy.outstanding("sarah", "me", Currencies.USD, "g", expenses, partial))
    }

    @Test
    fun requireWithinDebt_blocksOverpayment_allowsPartialAndExact() {
        SettlementPolicy.requireWithinDebt(pay("s1", "sarah", "me", usd(1)), expenses, emptyList())
        SettlementPolicy.requireWithinDebt(pay("s1", "sarah", "me", usd(3_000)), expenses, emptyList())
        val over = assertThrows(IllegalArgumentException::class.java) {
            SettlementPolicy.requireWithinDebt(pay("s1", "sarah", "me", usd(3_001)), expenses, emptyList())
        }
        assertTrue(over.message!!.contains("more than the outstanding debt"))
        val nothing = assertThrows(IllegalArgumentException::class.java) {
            SettlementPolicy.requireWithinDebt(pay("s1", "me", "sarah", usd(100)), expenses, emptyList())
        }
        assertTrue(nothing.message!!.contains("nothing to settle"))
        // Direct context uses the direct balance only.
        assertThrows(IllegalArgumentException::class.java) {
            SettlementPolicy.requireWithinDebt(pay("s1", "sarah", "me", usd(701), group = null), expenses, emptyList())
        }
    }

    @Test
    fun requireWithinDebt_retryOfTheSamePayment_isNotAnOverpayment() {
        val payment = pay("s1", "sarah", "me", usd(3_000))
        SettlementPolicy.requireWithinDebt(payment, expenses, listOf(payment))
        assertThrows(IllegalArgumentException::class.java) {
            SettlementPolicy.requireWithinDebt(payment.copy(id = "s2"), expenses, listOf(payment))
        }
    }

    @Test
    fun reversal_swapsParties_keepsAmountCurrencyGroup_andLinks() {
        val original = pay("s1", "sarah", "me", usd(2_500))
        val reversal = SettlementPolicy.reversal(original, "me", "  Paid by mistake ", listOf(original), now = 42L)
        assertEquals("reversal__s1", reversal.id)
        assertEquals(SettlementPolicy.reversalId("s1"), reversal.id)
        assertEquals("me", reversal.fromMemberId)
        assertEquals("sarah", reversal.toMemberId)
        assertEquals(original.amount, reversal.amount)
        assertEquals("g", reversal.groupId)
        assertEquals("s1", reversal.reversalOf)
        assertEquals("Paid by mistake", reversal.reason)
        assertEquals("me", reversal.createdBy)
        assertEquals(42L, reversal.timestamp)
        LedgerValidation.requireValid(reversal, "me")
    }

    @Test
    fun reversal_participantsOnly_once_neverOfAReversal_needsReason() {
        val original = pay("s1", "sarah", "me", usd(2_500))
        val reversal = SettlementPolicy.reversal(original, "sarah", "wrong", listOf(original), 1L)
        fun fails(block: () -> Unit) = assertThrows(IllegalArgumentException::class.java) { block() }.message!!

        assertTrue(fails { SettlementPolicy.reversal(original, "david", "x", listOf(original), 1L) }.contains("people in this payment"))
        assertTrue(fails { SettlementPolicy.reversal(original, "me", "x", listOf(original, reversal), 1L) }.contains("already reversed"))
        assertTrue(fails { SettlementPolicy.reversal(reversal, "me", "x", listOf(original, reversal), 1L) }.contains("can't be reversed"))
        assertTrue(fails { SettlementPolicy.reversal(original, "me", "   ", listOf(original), 1L) }.contains("why"))
        assertTrue(fails { SettlementPolicy.reversal(original, "me", "x".repeat(201), listOf(original), 1L) }.contains("200"))

        assertTrue(SettlementPolicy.canReverse(original, "me", listOf(original)))
        assertFalse(SettlementPolicy.canReverse(original, "david", listOf(original)))
        assertFalse(SettlementPolicy.canReverse(original, "me", listOf(original, reversal)))
        assertFalse(SettlementPolicy.canReverse(reversal, "me", listOf(original, reversal)))
    }

    @Test
    fun ledger_reversalNetsTheOriginalToZero_perCurrency_andStaysZeroSum() {
        val usdPay = pay("s1", "sarah", "me", usd(2_500))
        val pkrPay = pay("s2", "me", "sarah", pkr(10_000), group = null)
        val before = ledger.balances(expenses, emptyList())
        val paid = listOf(usdPay, pkrPay)
        val reversed = paid + paid.map { SettlementPolicy.reversal(it, "me", "undo", paid, 1L) }

        assertEquals(before, ledger.balances(expenses, reversed).mapValues { (_, m) -> m.filterValues { !it.isZero } })
        for ((currency, perMember) in ledger.balances(expenses, reversed)) {
            assertEquals("zero-sum in $currency", 0L, perMember.values.sumOf { it.minorUnits })
        }
        assertEquals(usd(3_000), SettlementPolicy.outstanding("sarah", "me", Currencies.USD, "g", expenses, reversed))
    }

    @Test
    fun directDebts_arePairwise_notSimplifiedAcrossPeople() {
        // I owe Sarah 10 directly, David owes me 10 directly: two debts, never "David pays Sarah".
        val direct = listOf(
            Expense("d1", null, "A", usd(1_000), "sarah", listOf(Split("me", usd(1_000)))),
            Expense("d2", null, "B", usd(1_000), "me", listOf(Split("david", usd(1_000)))),
        )
        assertEquals(
            listOf(Debt("david", "me", usd(1_000)), Debt("me", "sarah", usd(1_000))),
            SettlementPolicy.directDebts("me", direct, emptyList()),
        )
        assertNull(SettlementPolicy.directDebts("me", direct, emptyList()).firstOrNull { it.groupId != null })
    }

    /** The user's debts per context, as SplitwiseViewModel builds them: each group's simplified debts plus the direct ones. */
    private fun debtsOf(expenses: List<Expense>, settlements: List<Settlement>): List<Debt> =
        listOf("g", "h").flatMap { g ->
            ledger.simplifiedDebts(expenses.filter { it.groupId == g }, settlements.filter { it.groupId == g }, g)
        } + SettlementPolicy.directDebts("me", expenses, settlements)

    @Test
    fun settleAllWith_onePaymentPerContext_andRecordingThemZeroesEveryContext() {
        // On top of the fixture (Sarah owes me $30 in g and $7 direct; I owe her PKR 500 direct): I owe Sarah $20 in h.
        val all = expenses + Expense("e4", "h", "Taxi", usd(4_000), "sarah", listOf(Split("me", usd(2_000)), Split("sarah", usd(2_000))))
        val ids = generateSequence(1) { it + 1 }.map { "p$it" }.iterator()

        val plan = SettlementPolicy.settleAllWith("me", "sarah", debtsOf(all, emptyList()), now = 42L, idFactory = { ids.next() }, note = " cash ")

        // Each debt in its own direction and context, in full; opposite debts give opposite payments. Not David's.
        assertEquals(
            setOf(
                Triple("g", "sarah" to "me", usd(3_000)),
                Triple("h", "me" to "sarah", usd(2_000)),
                Triple(null, "sarah" to "me", usd(700)),
                Triple(null, "me" to "sarah", pkr(50_000)),
            ),
            plan.map { Triple(it.groupId, it.fromMemberId to it.toMemberId, it.amount) }.toSet(),
        )
        assertEquals(4, plan.size)
        assertEquals(listOf("p1", "p2", "p3", "p4"), plan.map { it.id })
        assertTrue(plan.all { it.timestamp == 42L && it.note == "cash" })

        // Recorded one after another, each passes the overpayment check, and every context ends at zero.
        val recorded = plan.fold(emptyList<Settlement>()) { done, payment ->
            SettlementPolicy.requireWithinDebt(payment, all, done)
            done + payment
        }
        assertTrue(personBalance("me", "sarah", debtsOf(all, recorded)).isEmpty())
        assertEquals(listOf(Debt("david", "me", usd(3_000), "g")), debtsOf(all, recorded))
    }

    @Test
    fun settleAllWith_nothingOpen_noPayments() {
        assertTrue(SettlementPolicy.settleAllWith("me", "sarah", listOf(Debt("david", "me", usd(100), "g")), 0L, { "x" }).isEmpty())
    }

    @Test
    fun validation_noteAndReversalFields() {
        val ok = pay("s1", "sarah", "me", usd(100)).copy(note = "x".repeat(500))
        LedgerValidation.requireValid(ok, "sarah")
        assertThrows(IllegalArgumentException::class.java) { LedgerValidation.requireValid(ok.copy(note = "x".repeat(501)), "sarah") }
        assertThrows(IllegalArgumentException::class.java) { LedgerValidation.requireValid(ok.copy(reason = "why"), "sarah") }
        assertThrows(IllegalArgumentException::class.java) { LedgerValidation.requireValid(ok.copy(id = "reversal__x"), "sarah") }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerValidation.requireValid(ok.copy(id = "reversal__other", reversalOf = "s0", reason = "why"), "sarah")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LedgerValidation.requireValid(ok.copy(id = "reversal__s0", reversalOf = "s0", reason = ""), "sarah")
        }
        LedgerValidation.requireValid(ok.copy(id = "reversal__s0", reversalOf = "s0", reason = "why"), "sarah")
    }

    @Test
    fun toConfirm_onlyStandingRecentPaymentsTheOtherSideRecorded() {
        val now = 1_800_000_000_000L
        fun paid(id: String, by: String, to: String = "me", daysAgo: Long = 1) = Settlement(
            id, "g1", if (to == "me") "sara" else "me", to, Money(41_100, Currencies.PKR),
            timestamp = now - daysAgo * 24 * 60 * 60 * 1000, createdBy = by,
        )
        val recordedBySara = paid("p1", by = "sara")
        val all = listOf(
            recordedBySara,
            paid("p2", by = "me"), // I said I was paid: no check
            paid("p3", by = "sara", to = "sara"), // I paid her
            paid("p4", by = "sara", daysAgo = 40), // too old
            paid("p5", by = "sara"), SettlementPolicy.reversal(paid("p5", by = "sara"), "me", "Not received", emptyList(), now),
            paid("p6", by = "sara"), // already confirmed
        )
        assertEquals(listOf(recordedBySara), SettlementPolicy.toConfirm("me", all, confirmed = setOf("p6"), now = now))
    }
}
