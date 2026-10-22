package com.example.splitwise.theme

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.hypot

class ContinuousShapeTest {

    private fun point(c: FloatArray, i: Int) = c[2 * i] to c[2 * i + 1]

    /** Cross product of the incoming and outgoing handles at a joint: 0 when the curve turns smoothly through it. */
    private fun kink(c: FloatArray, before: Int, at: Int, after: Int): Float {
        val (ax, ay) = point(c, before); val (bx, by) = point(c, at); val (cx, cy) = point(c, after)
        val ux = bx - ax; val uy = by - ay; val vx = cx - bx; val vy = cy - by
        return (ux * vy - uy * vx) / (hypot(ux, uy) * hypot(vx, vy))
    }

    @Test
    fun roomyCorner_startsAtOnePointSixRadii_andTurnsSmoothly() {
        val c = continuousCorner(radius = 10f, budget = 100f)
        assertEquals(16f, c[0], 1e-3f) // leaves the first edge 1.6 radii from the corner
        assertEquals(16f, c[19], 1e-3f) // and joins the second as far along it
        assertEquals(0f, c[1], 0f) // the ease-in's handles lie on the edge: no curvature where it leaves it
        assertEquals(0f, c[3], 0f)
        assertEquals(0f, c[5], 0f)
        // The arc's ends sit on the circle of the radius round (r, r).
        listOf(3, 6).forEach { i ->
            val (x, y) = point(c, i)
            assertEquals(10f, hypot(x - 10f, y - 10f), 1e-3f)
        }
        assertEquals(0f, kink(c, 2, 3, 4), 1e-3f) // ease-in into the arc
        assertEquals(0f, kink(c, 5, 6, 7), 1e-3f) // arc into the ease-out
    }

    @Test
    fun capsuleRadius_isAPlainQuarterCircle() {
        val c = continuousCorner(radius = 24f, budget = 24f)
        assertEquals(24f, c[0], 1e-3f) // no smoothing room: starts where a circular corner does
        val (x, y) = point(c, 3) // the ease-in collapses onto its start
        assertEquals(24f, x, 1e-3f)
        assertEquals(0f, y, 1e-3f)
    }

    @Test
    fun noRadius_isASharpCorner() {
        assertEquals(0f, continuousCorner(radius = 0f, budget = 24f).sum(), 0f)
    }
}
