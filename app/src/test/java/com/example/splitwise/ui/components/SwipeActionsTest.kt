package com.example.splitwise.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeActionsTest {
    // 1000px row, one 200px button: opens past 100px, full swipe at 600px.
    @Test
    fun release_springsClosedUnderHalfTheButton_opensPastIt() {
        assertEquals(SwipeSettle.Closed, swipeSettle(0f, 200f, 1000f))
        assertEquals(SwipeSettle.Closed, swipeSettle(99f, 200f, 1000f))
        assertEquals(SwipeSettle.Open, swipeSettle(100f, 200f, 1000f))
        // Pulled past the button but short of a full swipe: back to open.
        assertEquals(SwipeSettle.Open, swipeSettle(599f, 200f, 1000f))
    }

    @Test
    fun release_pastSixtyPercentOfTheRow_isAFullSwipe() {
        assertEquals(600f, fullSwipeAt(1000f, 200f), 1e-4f)
        assertEquals(SwipeSettle.Full, swipeSettle(600f, 200f, 1000f))
        assertEquals(SwipeSettle.Full, swipeSettle(1000f, 200f, 1000f))
    }

    @Test
    fun narrowRow_fullSwipeStaysWellPastTheButtons() {
        // 60% of 300px would be inside the 200px buttons; full swipe needs twice their width, out of reach here.
        assertEquals(400f, fullSwipeAt(300f, 200f), 1e-4f)
        assertEquals(SwipeSettle.Open, swipeSettle(300f, 200f, 300f))
        // Not measured yet: never a full swipe at rest.
        assertEquals(SwipeSettle.Closed, swipeSettle(0f, 200f, 0f))
    }
}
