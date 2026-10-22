package com.example.splitwise.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A rounded rectangle with iOS's continuous corners, [radius] on all four. */
fun ContinuousShape(radius: Dp) = ContinuousShape(CornerSize(radius), CornerSize(radius), CornerSize(radius), CornerSize(radius))

/**
 * iOS's continuous ("squircle") corners: each corner eases out of the straight edge (no jump in curvature where it
 * leaves it) into a shorter circular arc, as UIKit's `cornerCurve = .continuous` draws, instead of a quarter circle
 * butting onto the edge. Figma's construction at 60% smoothing, which matches iOS closely: a corner reaches 1.6x its
 * radius along each edge. Where there isn't that much room the smoothing gives way first, so a radius of half the
 * short side is a plain capsule, as iOS's capsules are.
 *
 * A [CornerBasedShape], so it serves as a Material shape, and Kyant's lens takes it (it refracts as the circular
 * corner, near enough at the rim).
 */
class ContinuousShape(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) :
    CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        ContinuousShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0f) return Outline.Rectangle(size.toRect())
        val ltr = layoutDirection == LayoutDirection.Ltr
        val (w, h) = size
        val budget = size.minDimension / 2
        return Outline.Generic(
            Path().apply {
                // Clockwise from the top left: each corner, the way back along the edge before it, the way on along the one after.
                corner(if (ltr) topStart else topEnd, budget, 0f, 0f, 0f, 1f, 1f, 0f, first = true)
                corner(if (ltr) topEnd else topStart, budget, w, 0f, -1f, 0f, 0f, 1f)
                corner(if (ltr) bottomEnd else bottomStart, budget, w, h, 0f, -1f, -1f, 0f)
                corner(if (ltr) bottomStart else bottomEnd, budget, 0f, h, 1f, 0f, 0f, -1f)
                close()
            },
        )
    }

    override fun equals(other: Any?) = other is ContinuousShape &&
        topStart == other.topStart && topEnd == other.topEnd && bottomEnd == other.bottomEnd && bottomStart == other.bottomStart

    override fun hashCode() = ((topStart.hashCode() * 31 + topEnd.hashCode()) * 31 + bottomEnd.hashCode()) * 31 + bottomStart.hashCode()

    override fun toString() = "ContinuousShape(topStart = $topStart, topEnd = $topEnd, bottomEnd = $bottomEnd, bottomStart = $bottomStart)"
}

/** One corner at ([cx], [cy]): [continuousCorner]'s points, x along ([ux], [uy]) and y along ([vx], [vy]). */
private fun Path.corner(radius: Float, budget: Float, cx: Float, cy: Float, ux: Float, uy: Float, vx: Float, vy: Float, first: Boolean = false) {
    val p = continuousCorner(radius, budget)
    fun x(i: Int) = cx + p[2 * i] * ux + p[2 * i + 1] * vx
    fun y(i: Int) = cy + p[2 * i] * uy + p[2 * i + 1] * vy
    if (first) moveTo(x(0), y(0)) else lineTo(x(0), y(0))
    for (i in 1..9 step 3) cubicTo(x(i), y(i), x(i + 1), y(i + 1), x(i + 2), y(i + 2))
}

private const val Smoothing = 0.6f

/**
 * A continuous corner of [radius] px with at most [budget] px of each edge to spend, in the corner's own frame: x
 * along the edge it leaves, y along the edge it joins, the corner point at 0. Ten points, x then y for each: where it
 * leaves the first edge, then three cubics (ease-in, the circular arc as one cubic, ease-out), the last ending on the
 * second edge. From Figma's "Desperately seeking squircles" (figma-squircle, MIT).
 */
internal fun continuousCorner(radius: Float, budget: Float): FloatArray {
    val r = radius.coerceIn(0f, budget)
    if (r == 0f) return FloatArray(20)
    val smoothing = min(Smoothing, budget / r - 1f) // gives way where the edges are too short for it
    val p = (1 + smoothing) * r // how far along each edge the corner starts
    val arc = (PI / 2 * (1 - smoothing)).toFloat() // the circular part, centred on the diagonal
    val s = sin(arc / 2) * r * sqrt(2f) // its extent along each axis
    val beta = (PI / 4 * smoothing).toFloat()
    val c = r * tan((PI / 2 - arc).toFloat() / 4) * cos(beta)
    val d = c * tan(beta)
    val b = (p - s - c - d) / 3
    val a = 2 * b
    // The arc from (s + d, d) to (d, s + d) round the centre (r, r), as one cubic: handles k along its tangents.
    val k = 4f / 3f * tan(arc / 4)
    val x0 = s + d - r
    val y0 = d - r
    return floatArrayOf(
        p, 0f,
        p - a, 0f, p - a - b, 0f, s + d, d,
        s + d + k * y0, d - k * x0, d - k * x0, s + d + k * y0, d, s + d,
        0f, p - a - b, 0f, p - a, 0f, p,
    )
}
