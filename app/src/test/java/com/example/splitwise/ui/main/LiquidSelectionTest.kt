package com.example.splitwise.ui.main

import androidx.compose.ui.MotionDurationScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class LiquidSelectionTest {
    @Test
    fun droplet_stretchesAlongTravelAndThins_clampedAt20Percent_squashesOnOvershoot() {
        assertEquals(1f, dropletLength(0f), 1e-4f)
        assertEquals(1f, dropletThickness(0f), 1e-4f)
        // 2 spans a second: 15% off the length's divisor, 5% thinner.
        assertEquals(1f / 0.85f, dropletLength(2f), 1e-4f)
        assertEquals(0.95f, dropletThickness(2f), 1e-4f)
        // However fast: 25% longer, 20% thinner at most.
        assertEquals(1.25f, dropletLength(100f), 1e-4f)
        assertEquals(0.8f, dropletThickness(100f), 1e-4f)
        // The trail overshooting on arrival (negative speed) squashes it, clamped the same.
        assertEquals(1f / 1.2f, dropletLength(-100f), 1e-4f)
        assertEquals(1.2f, dropletThickness(-100f), 1e-4f)
    }

    @Test
    fun capsule_growsByPixelsNotPercent_timesTheStretch_safeBeforeLayout() {
        // 20px more on a 100px side at full puff, then stretched 1.25x.
        assertEquals(1.5f, capsuleScale(puff = 1f, grow = 20f, side = 100f, stretch = 1.25f), 1e-4f)
        assertEquals(1f, capsuleScale(puff = 0f, grow = 20f, side = 100f, stretch = 1f), 1e-4f)
        // The puff's spring dips below rest on release.
        assertEquals(0.98f, capsuleScale(puff = -0.1f, grow = 20f, side = 100f, stretch = 1f), 1e-4f)
        // Not measured yet: no scale rather than NaN.
        assertEquals(1f, capsuleScale(puff = 0f, grow = 20f, side = 0f, stretch = 1f), 1e-4f)
    }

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
