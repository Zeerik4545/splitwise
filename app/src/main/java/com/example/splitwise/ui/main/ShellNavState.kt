package com.example.splitwise.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.navigation3.runtime.rememberNavBackStack

// ShellNavState itself is in shared commonMain. This stays on Android until the NavKeys are registered in one
// SavedStateConfiguration (iOS has no reflective rememberNavBackStack).

/** Selected tab and every back stack survive rotation and process death. */
@Composable
fun rememberShellNavState(): ShellNavState {
    val selected = rememberSaveable { mutableIntStateOf(0) }
    val stacks = TopLevelTab.entries.map { rememberNavBackStack(it.root) }
    return remember(selected, stacks) { ShellNavState(selected, stacks) }
}
