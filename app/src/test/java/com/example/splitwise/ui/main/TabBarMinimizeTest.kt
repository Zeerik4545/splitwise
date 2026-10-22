package com.example.splitwise.ui.main

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabBarMinimizeTest {

    private fun TabBarMinimize.scroll(dy: Float) {
        onPostScroll(Offset(0f, dy), Offset.Zero, NestedScrollSource.UserInput)
    }

    @Test
    fun foldsAfterTravelDownThePage_andOpensAfterAsMuchBack() {
        val bar = TabBarMinimize(travel = 24f).apply { touching = true }
        bar.scroll(-10f); bar.scroll(-10f)
        assertFalse(bar.minimized) // 20 of 24
        bar.scroll(-10f)
        assertTrue(bar.minimized)
        bar.scroll(10f); bar.scroll(10f)
        assertTrue(bar.minimized) // a turn restarts the count: 20 of 24 back
        bar.scroll(-1f); bar.scroll(20f)
        assertTrue(bar.minimized) // turned again: the count starts over
        bar.scroll(10f)
        assertFalse(bar.minimized)
    }

    @Test
    fun scrollingWithoutAFinger_leavesTheBar() {
        val bar = TabBarMinimize(travel = 24f)
        bar.scroll(-100f) // TalkBack, a test's scroll action, code
        assertFalse(bar.minimized)
    }
}
