package com.example.splitwise.ui.expense.composer

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerStateTest {

    private val us = Locale.US
    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    private fun form(amount: String, method: SplitMethodKind = SplitMethodKind.EQUAL, vararg inputs: Pair<String, String>) = ExpenseForm(
        groupId = "g", title = "Dinner", amountText = amount, currency = "USD", payerId = "a",
        participantIds = listOf("a", "b", "c"), method = method, inputs = inputs.toMap(), dateMillis = 1L,
    )

    // ---- allocation + remainder ----

    @Test
    fun equal_givesLeftoverCentToLowestIds_andIsBalanced() {
        val a = form("100").allocation(us)
        assertEquals(Remainder.Balanced, a.remainder)
        assertEquals(mapOf("a" to usd(3334), "b" to usd(3333), "c" to usd(3333)), a.shares)
        assertEquals(usd(10_000), a.allocated)
    }

    @Test
    fun exact_showsRemainingOverAndBalanced() {
        assertEquals(Remainder.Remaining(usd(2000)), form("100", SplitMethodKind.EXACT, "a" to "30", "b" to "50").allocation(us).remainder)
        val over = form("100", SplitMethodKind.EXACT, "a" to "30", "b" to "80").allocation(us)
        assertEquals(Remainder.Over(usd(1000)), over.remainder)
        assertEquals(usd(11_000), over.allocated)
        val ok = form("100", SplitMethodKind.EXACT, "a" to "30", "b" to "70", "c" to "0").allocation(us)
        assertTrue(ok.isComplete)
        assertEquals(usd(0), ok.shares["c"])
    }

    @Test
    fun exact_unreadableInput_isFlaggedOnThatPerson() {
        val a = form("100", SplitMethodKind.EXACT, "a" to "abc", "b" to "100").allocation(us)
        assertEquals(Remainder.InvalidInputs, a.remainder)
        assertEquals(setOf("a"), a.badInputs)
        assertNull(parseExactMinor("-5", Currencies.USD, us))
        assertEquals(0L, parseExactMinor("0", Currencies.USD, us))
    }

    @Test
    fun percent_6040_balances_andShowsPercentLeftOrOver() {
        val ok = form("50", SplitMethodKind.PERCENTAGE, "a" to "60", "b" to "40").allocation(us)
        assertTrue(ok.isComplete)
        assertEquals(usd(3000), ok.shares["a"])
        assertEquals(usd(2000), ok.shares["b"])
        assertEquals(Remainder.PercentLeft(4000), form("50", SplitMethodKind.PERCENTAGE, "a" to "60").allocation(us).remainder)
        assertEquals(Remainder.PercentOver(1000), form("50", SplitMethodKind.PERCENTAGE, "a" to "60", "b" to "50").allocation(us).remainder)
    }

    @Test
    fun percent_parsesUpToTwoDecimals_toBasisPoints() {
        assertEquals(1250, parsePercentBasisPoints("12.5", us))
        assertEquals(1255, parsePercentBasisPoints("12.55%", us))
        assertEquals(3333, parsePercentBasisPoints("33,33", Locale.GERMANY))
        assertEquals(10_000, parsePercentBasisPoints("100", us))
        assertEquals(0, parsePercentBasisPoints(" ", us))
        assertNull(parsePercentBasisPoints("12.555", us))
        assertNull(parsePercentBasisPoints("100.01", us))
        assertNull(parsePercentBasisPoints("-5", us))
        assertNull(parsePercentBasisPoints("abc", us))
    }

    @Test
    fun shares_2to1_andAllZeroNeedsShares() {
        val a = form("90", SplitMethodKind.SHARES, "a" to "2", "b" to "1").allocation(us)
        assertEquals(mapOf("a" to usd(6000), "b" to usd(3000), "c" to usd(0)), a.shares)
        assertEquals(Remainder.NeedsShares, form("90", SplitMethodKind.SHARES).allocation(us).remainder)
        assertNull(parseShareWeight("1.5"))
        assertNull(parseShareWeight("-1"))
    }

    @Test
    fun noAmountOrNoParticipants_explainWhatsMissing() {
        assertEquals(Remainder.NeedsAmount, form("").allocation(us).remainder)
        assertEquals(Remainder.NeedsParticipants, form("10").copy(participantIds = emptyList()).allocation(us).remainder)
    }

    // ---- method switch (UC-04) ----

    @Test
    fun switchingMethod_asksOnlyWhenCustomValuesExist_andClearsThem() {
        val plain = form("100", SplitMethodKind.EXACT)
        assertFalse(plain.switchNeedsConfirm(SplitMethodKind.SHARES))
        val typed = form("100", SplitMethodKind.EXACT, "a" to "10")
        assertTrue(typed.switchNeedsConfirm(SplitMethodKind.SHARES))
        assertFalse(typed.switchNeedsConfirm(SplitMethodKind.EXACT))
        val switched = typed.withMethod(SplitMethodKind.SHARES)
        assertEquals(SplitMethodKind.SHARES, switched.method)
        assertTrue(switched.inputs.isEmpty())
    }

    // ---- validation + building ----

    @Test
    fun validate_attachesEachProblemToItsField() {
        val errors = ExpenseForm(amountText = "abc", payerId = "a", participantIds = listOf("a")).validate(us)
        assertTrue(errors.context)
        assertEquals(MoneyParseResult.Invalid.Reason.NOT_A_NUMBER, errors.amount)
        assertFalse(errors.split) // no split error on top of an amount error
        assertTrue(form("100", SplitMethodKind.EXACT, "a" to "1").validate(us).split)
        assertFalse(form("100").validate(us).hasAny)
    }

    @Test
    fun blankDescription_isOptional_andSavesTheCategoryName() {
        val blank = form("30").copy(title = "  ", category = ExpenseCategory.FOOD_AND_DRINKS)
        assertFalse(blank.validate(us).hasAny)
        assertEquals("Food & Drinks", blank.toExpense("id1", "a", 1, us)!!.title)
        assertEquals("General", blank.copy(category = ExpenseCategory.OTHER).toExpense("id1", "a", 1, us)!!.title)
        assertEquals("Sushi", blank.copy(title = " Sushi ").toExpense("id1", "a", 1, us)!!.title)
    }

    @Test
    fun toExpense_storesMethodAndInputs() {
        val e = form("50", SplitMethodKind.PERCENTAGE, "a" to "60", "b" to "40").toExpense("id1", "a", 1, us)!!
        assertEquals(SplitMethodKind.PERCENTAGE, e.splitMethod)
        assertEquals(mapOf("a" to 6000L, "b" to 4000L, "c" to 0L), e.splitInputs)
        assertEquals(usd(5000), e.total)
        assertNull(form("50", SplitMethodKind.PERCENTAGE, "a" to "60").toExpense("id1", "a", 1, us))
    }

    @Test
    fun prefill_reproducesStoredSplit_andFallsBackToExact() {
        val pct = form("50", SplitMethodKind.PERCENTAGE, "a" to "60", "b" to "40").toExpense("id1", "a", 1, us)!!
        val back = formFromExpense(pct, "a", us)
        assertEquals(SplitMethodKind.PERCENTAGE, back.method)
        assertEquals("60", back.inputs["a"])
        // A record whose stored method doesn't explain its splits (EQUAL by default, uneven amounts).
        val legacy = Expense(
            id = "x", groupId = null, title = "Taxi", total = usd(1500), paidById = "a",
            splits = listOf(Split("a", usd(1000)), Split("b", usd(500))),
        )
        val form = formFromExpense(legacy, "a", us)
        assertEquals(SplitMethodKind.EXACT, form.method)
        assertEquals("b", form.personId)
        assertEquals(legacy.splits, form.toExpense("x", "", 1, us)!!.splits)
    }

    @Test
    fun dirty_onlyAfterARealChange() {
        val draft = ComposerDraft.forCreate("id", form("10"))
        assertFalse(draft.isDirty)
        assertTrue(draft.copy(form = draft.form.copy(title = "Lunch")).isDirty)
        // Toggling someone off and on again isn't a change.
        val toggled = draft.form.withParticipant("b", false).withParticipant("b", true)
        assertFalse(draft.copy(form = toggled).isDirty)
    }

    @Test
    fun unchanged_onlyForAnEditThatChangesNothing() {
        val edit = ComposerDraft.forEdit(form("90").toExpense("e", "a", 1, us)!!, "a", us)
        assertTrue(edit.unchanged(us))
        assertFalse(edit.copy(form = edit.form.copy(amountText = "120")).unchanged(us))
        assertFalse(edit.copy(form = edit.form.copy(payerId = "b")).unchanged(us))
        assertFalse(ComposerDraft.forCreate("e", form("90")).unchanged(us))
    }

    @Test
    fun reason_isRequiredForEdits_only() {
        val create = ComposerDraft.forCreate("id", form("10"))
        assertTrue(create.reasonValid)
        val edit = create.copy(editing = true)
        assertFalse(edit.reasonValid)
        assertTrue(edit.copy(reason = "Typo").reasonValid)
        assertFalse(edit.copy(reason = "x".repeat(201)).reasonValid)
    }

    // ---- edit + conflict against the in-memory repository ----

    @Test
    fun conflict_reviewTheirVersion_keepsReason_thenSaveBumpsVersion() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()
        val loaded = repo.expenses.value.first { it.id == "exp_1" } // Alex's Tokyo dinner, version 1
        var draft = ComposerDraft.forEdit(loaded, "user_me", us)
        assertEquals(SplitMethodKind.EQUAL, draft.form.method)
        draft = draft.copy(form = draft.form.copy(title = "Sushi"), reason = "Shorter name")

        // Someone else saves first.
        repo.updateExpense(loaded.copy(total = usd(15_000), splits = loaded.splits.map { it.copy(amount = usd(5000)) }), 1, "Tip").getOrThrow()

        val stale = repo.updateExpense(draft.expense(us)!!, draft.loadedVersion, draft.reason)
        val conflict = stale.exceptionOrNull() as ExpenseConflictException
        draft = draft.withConflict(conflict.latest, "user_me", us)
        assertEquals(2, draft.conflict!!.version)

        draft = draft.acceptConflict()
        assertNull(draft.conflict)
        assertEquals("Shorter name", draft.reason)
        assertEquals(2, draft.loadedVersion)
        assertEquals("150.00", draft.form.amountText)
        assertFalse(draft.form != draft.initial)

        draft = draft.copy(form = draft.form.copy(title = "Sushi"))
        val saved = repo.updateExpense(draft.expense(us)!!, draft.loadedVersion, draft.reason).getOrThrow()
        assertEquals(3, saved.version)
        assertEquals("Sushi", saved.title)
        assertNotNull(repo.loadRevisions("exp_1").getOrThrow().firstOrNull { it.reason == "Shorter name" })
    }

    // ---- personal ("Just me") ----

    @Test
    fun personal_isAllTheUsers_noGroup_andEditsBackAsPersonal() {
        val personal = form("12.50").withPersonal("a")
        val expense = personal.toExpense("e1", createdBy = "a", version = 1, locale = us)!!
        assertNull(expense.groupId)
        assertEquals(listOf(Split("a", usd(1250))), expense.splits)
        assertEquals("a", expense.paidById)
        assertTrue(formFromExpense(expense, "a", us).personal)
        assertFalse(formFromExpense(expense.copy(splits = listOf(Split("a", usd(625)), Split("b", usd(625)))), "a", us).personal)
    }

    /** The BigDecimal code these replaced (docs/IOS_PORT.md, Phase 4 step B), for every value they can meet and more. */
    @Test
    fun percentParsingAndText_matchBigDecimal() {
        for (bp in -10_050L..100_050L) {
            assertEquals(java.math.BigDecimal.valueOf(bp, 2).stripTrailingZeros().toPlainString(), percentText(bp))
        }
        for (whole in listOf("0", "00", "007", "5", "12", "99", "100", "101", "999")) for (frac in listOf("", ".", ".0", ".5", ".05", ".50", ".99")) {
            val text = "$whole$frac"
            val old = java.math.BigDecimal(text).movePointRight(2).toInt().takeIf { it <= 10_000 }
            assertEquals(text, old, parsePercentBasisPoints(text, us))
        }
    }
}
