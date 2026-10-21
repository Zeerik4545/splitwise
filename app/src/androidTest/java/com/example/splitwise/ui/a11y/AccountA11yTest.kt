package com.example.splitwise.ui.a11y

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Account hub and each of its sub-screens. */
@RunWith(Parameterized::class)
class AccountA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    @Test
    fun hubAndSubScreens() {
        launch()
        tab("Account")
        check("Account")
        assertReachable("Sign out")

        listOf("Profile", "Default currency", "Appearance", "Security", "Privacy & data").forEach { row ->
            click(row)
            check(row)
            back()
        }
    }
}
