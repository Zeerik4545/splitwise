package com.example.splitwise.ui.expense.detail

import com.example.splitwise.data.model.Expense
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.domain.money.PlatformLocale
import com.example.splitwise.ui.format.defaultLocale

// Pure logic behind the expense detail screen, kept free of Android so it's JVM unit-testable.

enum class ExpenseField { TITLE, TOTAL, PAYER, SHARES, DATE, NOTES, CATEGORY }

/** One changed field, already formatted for display. Blank [before]/[after] means "none" (e.g. notes). */
data class FieldChange(val field: ExpenseField, val before: String, val after: String)

/** The fields that differ between two versions of an expense, in display order; unchanged fields are left out. */
fun summarizeChanges(
    before: Expense,
    after: Expense,
    nameOf: (String) -> String,
    locale: PlatformLocale = defaultLocale(),
): List<FieldChange> {
    fun shares(e: Expense) = e.splits.joinToString(", ") { "${nameOf(it.memberId)} ${Formatters.money(it.amount, locale)}" }
    fun date(e: Expense) = Formatters.shortDate(e.timestamp, locale)
    return buildList {
        fun changed(field: ExpenseField, differs: Boolean, b: String, a: String) {
            if (differs) add(FieldChange(field, b, a))
        }
        changed(ExpenseField.TITLE, before.title != after.title, before.title, after.title)
        changed(ExpenseField.TOTAL, before.total != after.total, Formatters.money(before.total, locale), Formatters.money(after.total, locale))
        changed(ExpenseField.PAYER, before.paidById != after.paidById, nameOf(before.paidById), nameOf(after.paidById))
        changed(
            ExpenseField.SHARES,
            before.splits.sortedBy { it.memberId } != after.splits.sortedBy { it.memberId },
            shares(before),
            shares(after),
        )
        // Day-level: the expense date is a calendar date, so a time-only difference isn't a change.
        changed(ExpenseField.DATE, date(before) != date(after), date(before), date(after))
        changed(ExpenseField.NOTES, before.notes.trim() != after.notes.trim(), before.notes.trim(), after.notes.trim())
        changed(ExpenseField.CATEGORY, before.category != after.category, before.category.displayName, after.category.displayName)
    }
}
