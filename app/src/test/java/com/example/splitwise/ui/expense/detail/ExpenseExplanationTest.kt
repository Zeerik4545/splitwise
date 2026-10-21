package com.example.splitwise.ui.expense.detail

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ExpenseExplanationTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    private val dinner = Expense(
        id = "e1", groupId = "g1", title = "Dinner", total = usd(9_000), paidById = "me",
        splits = listOf(Split("me", usd(3_000)), Split("sarah", usd(3_000)), Split("guest_kenji", usd(3_000))),
        timestamp = 1_760_000_000_000L,
    )

    // ---- Revision diff ----

    private val names = mapOf("me" to "Alex", "sarah" to "Sarah", "guest_kenji" to "Kenji", "david" to "David")
    private fun diff(before: Expense, after: Expense) = summarizeChanges(before, after, { names.getValue(it) }, Locale.US)

    @Test
    fun noChanges_isEmpty() {
        assertEquals(emptyList<FieldChange>(), diff(dinner, dinner.copy(version = 2, updatedBy = "me")))
    }

    @Test
    fun onlyChangedFieldsAreListed() {
        val after = dinner.copy(title = "Team dinner", notes = "Birthday")
        assertEquals(
            listOf(FieldChange(ExpenseField.TITLE, "Dinner", "Team dinner"), FieldChange(ExpenseField.NOTES, "", "Birthday")),
            diff(dinner, after),
        )
    }

    @Test
    fun totalPayerSharesCategory_areFormatted() {
        val after = dinner.copy(
            total = usd(6_000), paidById = "sarah", category = ExpenseCategory.GROCERIES,
            splits = listOf(Split("me", usd(3_000)), Split("sarah", usd(3_000))),
        )
        assertEquals(
            listOf(
                FieldChange(ExpenseField.TOTAL, "$90.00", "$60.00"),
                FieldChange(ExpenseField.PAYER, "Alex", "Sarah"),
                FieldChange(ExpenseField.SHARES, "Alex $30.00, Sarah $30.00, Kenji $30.00", "Alex $30.00, Sarah $30.00"),
                FieldChange(ExpenseField.CATEGORY, "General", "Groceries"),
            ),
            diff(dinner, after),
        )
    }

    @Test
    fun reorderedShares_andSameDayTime_areNotChanges() {
        val after = dinner.copy(splits = dinner.splits.reversed(), timestamp = dinner.timestamp + 60_000)
        assertEquals(emptyList<FieldChange>(), diff(dinner, after))
    }

    @Test
    fun dateChange_isListed() {
        val after = dinner.copy(timestamp = dinner.timestamp + 3 * 86_400_000L)
        assertEquals(listOf(ExpenseField.DATE), diff(dinner, after).map { it.field })
    }

    @Test
    fun currencyChange_showsBothCurrencies() {
        val after = dinner.copy(total = Money(9_000, Currencies.EUR), splits = dinner.splits.map { it.copy(amount = Money(3_000, Currencies.EUR)) })
        val total = diff(dinner, after).first { it.field == ExpenseField.TOTAL }
        assertEquals("$90.00" to "€90.00", total.before to total.after)
    }
}
