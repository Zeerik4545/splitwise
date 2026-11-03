package com.example.splitwise.ui.main

import androidx.compose.ui.MotionDurationScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class LiquidSelectionTest {
    @Test
    fun drag_snapsToTheNearestSlot_withinTheBar() {
        assertEquals(1, nearestSlot(1.49f, 4))
        assertEquals(2, nearestSlot(1.51f, 4))
        assertEquals(0, nearestSlot(-0.4f, 4))
        assertEquals(3, nearestSlot(3.4f, 4))
    }

    @Test
    fun slotUnderFinger_mirrorsInRtl_gutterBelongsToTheEndSlot() {
        // 400px bar, 10px gutters, 4 slots of 95px.
        assertEquals(0, slotAt(104f, 400f, 10f, 4, rtl = false))
        assertEquals(1, slotAt(106f, 400f, 10f, 4, rtl = false))
        assertEquals(0, slotAt(5f, 400f, 10f, 4, rtl = false))
        assertEquals(3, slotAt(395f, 400f, 10f, 4, rtl = false))
        assertEquals(0, slotAt(395f, 400f, 10f, 4, rtl = true))
        assertEquals(3, slotAt(10f, 400f, 10f, 4, rtl = true))
    }

    @Test
    fun dragOffTheCapsule_grabsItCentredUnderTheFinger() {
        // 400px bar, 10px gutters, 4 slots of 95px: slot 2's centre is at 10 + 2.5 * 95 = 247.5.
        assertEquals(2f, slotsAt(247.5f, 400f, 10f, 4, rtl = false), 1e-4f)
        assertEquals(1.5f, slotsAt(200f, 400f, 10f, 4, rtl = false), 1e-4f)
        assertEquals(1f, slotsAt(247.5f, 400f, 10f, 4, rtl = true), 1e-4f)
        // The gutters hold it at the ends.
        assertEquals(0f, slotsAt(2f, 400f, 10f, 4, rtl = false), 1e-4f)
        assertEquals(3f, slotsAt(398f, 400f, 10f, 4, rtl = false), 1e-4f)
    }

    @Test
    fun bar_leansAfterTheDrag_easingOutToItsMax() {
        assertEquals(0f, rubberBand(0f, 300f, 12f), 1e-4f)
        assertEquals(12f, rubberBand(300f, 300f, 12f), 1e-4f)
        assertEquals(12f, rubberBand(900f, 300f, 12f), 1e-4f)
        assertEquals(-12f, rubberBand(-300f, 300f, 12f), 1e-4f)
        // Eases out: half the drag leans more than half the way.
        assertTrue(rubberBand(150f, 300f, 12f) in 6.5f..12f)
        assertEquals(0f, rubberBand(50f, 0f, 12f), 1e-4f)
    }

    @Test
    fun reducedMotion_onlyWhenAnimationsAreOff() {
        assertTrue(reducedMotion(scale(0f)))
        assertFalse(reducedMotion(scale(1f)))
        assertFalse(reducedMotion(scale(0.5f)))
        // No scale in the context (not on a frame clock): animate as usual.
        assertFalse(reducedMotion(EmptyCoroutineContext))
    }

    private fun scale(factor: Float) = object : MotionDurationScale {
        override val scaleFactor = factor
    }
}
