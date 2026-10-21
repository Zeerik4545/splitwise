package com.example.splitwise.ui.a11y

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Expense detail, and the expense composer with its validation errors. */
@RunWith(Parameterized::class)
class ExpenseA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    @Test
    fun detailAndComposer() {
        launch()
        tab("Activity")
        click("Sushi Dinner at Shibuya", substring = true)
        check("Expense detail")

        tab("Overview")
        click("Add expense")
        check("Expense composer")
        click("Add expense") // the dock's save button, on an empty form: field errors
        check("Expense composer errors")
        assertReachable("Add expense")
    }
}
