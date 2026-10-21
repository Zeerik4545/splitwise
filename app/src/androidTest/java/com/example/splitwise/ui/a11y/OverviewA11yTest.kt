package com.example.splitwise.ui.a11y

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Overview, global Search and Activity, under default, 200% font and RTL. */
@RunWith(Parameterized::class)
class OverviewA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    @Test
    fun overviewSearchActivity() {
        launch()
        check("Overview")
        assertReachable("Add expense")
        assertReachable("David Kim owes you", substring = true) // the first debt's settle action names the debt
        assertReachable("See all")

        click("Search everything")
        rule.onNode(hasSetTextAction()).performTextInput("Tokyo")
        rule.waitForIdle()
        check("Search")
        back()

        tab("Activity")
        check("Activity")
    }
}
