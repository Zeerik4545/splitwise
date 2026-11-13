package com.example.splitwise.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

const val PACKAGE = "com.nexanod.bill_buddy"

// Matches the Compose testTag (exposed as a resource id by MainActivity's testTagsAsResourceId).
private val ACTIVITY_LIST = By.res("activity_list")
private val ADD_EXPENSE = By.desc("Add expense")

// Generous: shared emulators can take >10 s per screen. A real device needs far less.
private const val TIMEOUT_MS = 20_000L

private fun MacrobenchmarkScope.await(selector: BySelector, what: String): UiObject2 =
    device.wait(Until.findObject(selector), TIMEOUT_MS) ?: error("$what not shown")

/** Benchmark variants start signed in on the in-memory sample ledger, on the Overview tab. */
fun MacrobenchmarkScope.openActivityTab() {
    await(By.text("Activity"), "Activity tab").click()
    await(ACTIVITY_LIST, "Activity list")
}

fun MacrobenchmarkScope.flingActivityList() {
    // Re-find the list for every fling: the node goes stale while the list recomposes.
    for (direction in listOf(Direction.DOWN, Direction.DOWN, Direction.UP)) {
        val list = await(ACTIVITY_LIST, "Activity list")
        list.setGestureMargin(device.displayWidth / 5) // keep off the system navigation edges
        list.fling(direction)
        device.waitForIdle()
    }
}

/** From Overview (the FAB isn't on the Activity tab); returns to Overview. */
fun MacrobenchmarkScope.openAndCloseComposer() {
    await(ADD_EXPENSE, "Add expense FAB").click()
    // The composer hides the bottom bar; wait for it to be gone before going back.
    device.wait(Until.gone(ADD_EXPENSE), TIMEOUT_MS)
    device.pressBack()
    await(ADD_EXPENSE, "Overview after closing the composer")
}
