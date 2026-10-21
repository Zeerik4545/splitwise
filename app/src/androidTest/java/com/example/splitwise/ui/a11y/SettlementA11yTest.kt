package com.example.splitwise.ui.a11y

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Record payment (form, review) and the recorded payment's detail. */
@RunWith(Parameterized::class)
class SettlementA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    @Test
    fun recordReviewDetail() {
        launch()
        click("David Kim owes you", substring = true) // Overview's first debt
        check("Record payment")
        assertReachable("Review")

        click("Review")
        check("Review payment")
        assertReachable("Record payment")

        click("Record payment")
        check("Payment detail")
    }
}
