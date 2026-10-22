package com.example.splitwise.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

class LiquidSwellTest {
    @Test
    fun smallControlsSwellMore_capped_wideOnesLess_noneWhenStill() {
        // 4px of growth: a 40px button would take 10%, capped at 8%; a 320px one takes 1.25%.
        assertEquals(1.08f, liquidSwell(progress = 1f, longerSide = 40f, grow = 4f, still = false), 1e-4f)
        assertEquals(1.0125f, liquidSwell(progress = 1f, longerSide = 320f, grow = 4f, still = false), 1e-4f)
        assertEquals(1f, liquidSwell(progress = 0f, longerSide = 40f, grow = 4f, still = false), 1e-4f)
        // The release spring overshoots below 0: the glass dips just under rest before settling.
        assertEquals(0.992f, liquidSwell(progress = -0.1f, longerSide = 40f, grow = 4f, still = false), 1e-4f)
        // Animations off: no swell at all, whatever the progress.
        assertEquals(1f, liquidSwell(progress = 1f, longerSide = 40f, grow = 4f, still = true), 1e-4f)
        assertEquals(1f, liquidSwell(progress = 1f, longerSide = 0f, grow = 4f, still = false), 1e-4f)
    }
}
