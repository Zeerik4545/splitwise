package com.example.splitwise.ui.main

import com.example.splitwise.NewGroup
import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.GroupDetail
import com.example.splitwise.PersonDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellNavStateTest {
    private fun newState() = ShellNavState(
        mutableIntStateOf(0),
        TopLevelTab.entries.map { mutableListOf<NavKey>(it.root) },
    )

    @Test
    fun push_goesOntoCurrentTabOnly_andTabsKeepTheirStacks() {
        val nav = newState()
        nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)
        nav.push(GroupDetail("g1"))
        nav.selectTab(TopLevelTab.ACTIVITY)
        nav.push(PersonDetail("p1"))

        nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)
        assertEquals(listOf(TopLevelTab.GROUPS_AND_PEOPLE.root, GroupDetail("g1")), nav.currentStack)
        assertEquals(listOf(TopLevelTab.OVERVIEW, TopLevelTab.GROUPS_AND_PEOPLE), nav.visibleTabs)
    }

    @Test
    fun reselectingCurrentTab_popsToRoot() {
        val nav = newState()
        nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)
        nav.push(GroupDetail("g1"))
        nav.push(PersonDetail("p1"))

        nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)

        assertEquals(TopLevelTab.GROUPS_AND_PEOPLE, nav.selectedTab)
        assertEquals(listOf(TopLevelTab.GROUPS_AND_PEOPLE.root), nav.currentStack)
    }

    @Test
    fun back_popsStack_thenReturnsToOverview_thenStaysAtOverviewRoot() {
        val nav = newState()
        nav.selectTab(TopLevelTab.ACCOUNT)
        nav.push(GroupDetail("g1"))

        nav.goBack()
        assertEquals(TopLevelTab.ACCOUNT, nav.selectedTab)
        assertTrue(nav.isAtRoot)

        nav.goBack()
        assertEquals(TopLevelTab.OVERVIEW, nav.selectedTab)
        assertEquals(listOf(TopLevelTab.OVERVIEW), nav.visibleTabs)

        // At the start root NavDisplay has a single entry, so the system handles back (app exits).
        nav.goBack()
        assertEquals(TopLevelTab.OVERVIEW, nav.selectedTab)
        assertEquals(listOf(TopLevelTab.OVERVIEW.root), nav.currentStack)
    }

    @Test
    fun replaceTop_swapsComposerForCreatedGroup_soBackSkipsIt() {
        val nav = newState()
        nav.selectTab(TopLevelTab.GROUPS_AND_PEOPLE)
        nav.push(NewGroup)

        nav.replaceTop(GroupDetail("g1"))
        assertEquals(listOf(TopLevelTab.GROUPS_AND_PEOPLE.root, GroupDetail("g1")), nav.currentStack)

        nav.goBack()
        assertTrue(nav.isAtRoot)
    }
}
