package com.example.splitwise.ui.main

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassMenuBoundsTest {
    private val space = Size(400f, 800f)
    private val menu = Size(240f, 300f)

    private fun bounds(anchor: Rect) = menuBounds(anchor, menu, space, gutter = 16f, gap = 8f)

    @Test
    fun opensUnderTheAnchor_flipsAboveWithoutRoom_alignsToItsSide_staysInTheGutter() {
        // A ⋮ in the top bar's end corner: under it, right edges lined up.
        assertEquals(Rect(Offset(136f, 112f), menu), bounds(Rect(328f, 56f, 376f, 104f)))
        // A control near the bottom: above it.
        assertEquals(Rect(Offset(136f, 392f), menu), bounds(Rect(328f, 700f, 376f, 748f)))
        // In the start half: left edges lined up.
        assertEquals(Rect(Offset(24f, 112f), menu), bounds(Rect(24f, 56f, 72f, 104f)))
        // Hard against the edge: kept 16px in.
        assertEquals(Rect(Offset(16f, 112f), menu), bounds(Rect(0f, 56f, 48f, 104f)))
        // Too tall for either side: measured to the larger room (here below, 428px), it fills it to the gutter.
        val tall = Size(240f, 428f)
        assertEquals(Rect(Offset(136f, 356f), tall), menuBounds(Rect(328f, 300f, 376f, 348f), tall, space, gutter = 16f, gap = 8f))
    }
}
