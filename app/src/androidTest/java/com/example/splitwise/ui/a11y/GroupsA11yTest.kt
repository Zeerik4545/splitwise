package com.example.splitwise.ui.a11y

import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Groups & People hub, group detail with its balances and settings, Add people, person detail, and the group composer
 * with its validation errors and its people list on contacts.
 */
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
        click("Balances")
        check("Group balances")
        back()
        click("Group settings")
        check("Group settings")
        click("Add people")
        check("Add people")
        click("Close")
        back()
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
        click("Show contacts")
        check("Group composer contacts")
        assertReachable("Show friends")
    }
}
