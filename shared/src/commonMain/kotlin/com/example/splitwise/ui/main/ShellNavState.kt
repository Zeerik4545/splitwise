package com.example.splitwise.ui.main

import org.jetbrains.compose.resources.StringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import com.example.splitwise.Account
import com.example.splitwise.Activity
import com.example.splitwise.GroupsAndPeople
import com.example.splitwise.NavKeys
import com.example.splitwise.Overview
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.nav_account
import com.example.splitwise.resources.nav_activity
import com.example.splitwise.resources.nav_groups_people
import com.example.splitwise.resources.nav_overview

/** Bottom-bar destinations, in display order. The first one is the start destination. */
enum class TopLevelTab(val root: NavKey, val label: StringResource, val icon: ImageVector) {
    OVERVIEW(Overview, Res.string.nav_overview, Icons.Default.Home),
    GROUPS_AND_PEOPLE(GroupsAndPeople, Res.string.nav_groups_people, Icons.Default.Group),
    ACTIVITY(Activity, Res.string.nav_activity, Icons.AutoMirrored.Filled.List),
    ACCOUNT(Account, Res.string.nav_account, Icons.Default.AccountCircle),
}

/**
 * Navigation 3 "multiple back stacks": one back stack per [TopLevelTab] plus the selected tab.
 *
 * Back pops the current stack; at a non-start root it returns to the start tab; at the start
 * root there is nothing to pop, so NavDisplay lets the system handle it (the app exits).
 */
class ShellNavState(
    selectedIndex: MutableIntState,
    /** Indexed by [TopLevelTab.ordinal]; each starts with that tab's root. */
    val stacks: List<MutableList<NavKey>>,
) {
    private var selectedIndex by selectedIndex

    val selectedTab: TopLevelTab get() = TopLevelTab.entries[selectedIndex]
    val currentStack: List<NavKey> get() = stacks[selectedIndex]
    val isAtRoot: Boolean get() = currentStack.size == 1

    /** Stacks shown by NavDisplay, bottom to top: the start tab's stack stays underneath so back lands there. */
    val visibleTabs: List<TopLevelTab>
        get() = if (selectedIndex == 0) listOf(TopLevelTab.entries[0]) else listOf(TopLevelTab.entries[0], selectedTab)

    /** Switches tabs; re-selecting the current tab pops it to its root. */
    fun selectTab(tab: TopLevelTab) {
        if (tab.ordinal == selectedIndex) {
            val stack = stacks[selectedIndex]
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        } else {
            selectedIndex = tab.ordinal
        }
    }

    fun push(key: NavKey) {
        stacks[selectedIndex].add(key)
    }

    /** Swaps the top entry (e.g. the group composer for the group it created) so back skips it. */
    fun replaceTop(key: NavKey) {
        val stack = stacks[selectedIndex]
        if (stack.size > 1) stack[stack.lastIndex] = key else stack.add(key)
    }

    fun goBack() {
        val stack = stacks[selectedIndex]
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            selectedIndex != 0 -> selectedIndex = 0
        }
    }
}

/** Selected tab and every back stack survive rotation and process death. */
@Composable
fun rememberShellNavState(): ShellNavState {
    val selected = rememberSaveable { mutableIntStateOf(0) }
    val stacks = TopLevelTab.entries.map { rememberNavBackStack(NavKeys, it.root) }
    return remember(selected, stacks) { ShellNavState(selected, stacks) }
}
