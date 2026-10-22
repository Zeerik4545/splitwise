package com.example.splitwise.ui.a11y

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Groups & People hub, group/person detail, Add people, and the group composer with its validation errors. */
@RunWith(Parameterized::class)
class GroupsA11yTest(mode: A11yMode) : ShellA11yTest(mode) {

    @Test
    fun groupsAndPeople() {
        launch()
        tab("Groups & People")
        check("Groups list")
        assertReachable("New group")

        click("Trip to Tokyo 🇯🇵")
        check("Group detail")
        assertReachable("Add expense in Trip to Tokyo 🇯🇵")
        click("Add people")
        check("Add people")
        click("Close")
        back()

        click("People")
        check("People list")
        assertReachable("Add friend")
        click("Sarah Chen")
        check("Person detail")
        assertReachable("Add expense with Sarah Chen")
        back()

        click("Groups")
        click("New group")
        check("Group composer")
        click("Create group")
        check("Group composer errors")
        assertReachable("Create group")
    }
}
