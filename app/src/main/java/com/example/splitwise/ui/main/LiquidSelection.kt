package com.example.splitwise.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The motion of a liquid selection, iOS 26's tab bar, shared by [GlassTabBar] and [GlassSegmentedRow]. Adapted from
 * Kyant0/AndroidLiquidGlass catalog (Apache-2.0): its DampedDragAnimation and LiquidBottomTabs.
 *
 * [position] is the capsule's slot as a float. As on iOS, only the bar reacts to the touch: a tap presses it ([pressure]
 * to 1: the bar swells under a light) while the capsule slides to the new slot, unchanged in shape, and lets go once
 * it's nearly there. A drag carries the capsule (the bar leans up to 4dp after the finger); one that starts off the
 * capsule first pulls it under the finger. On release it settles in the nearest slot.
 *
 * Everything here is read in the layout, layer and draw phases only: a move never recomposes. With animations off
 * (animator duration scale 0) it jumps: no press, no lean.
 */
@Stable
internal class LiquidSelection(initial: Int, val count: Int, private val scope: CoroutineScope) {
    /** The slot it's at or flowing to. */
    var target = initial
        private set

    /** Where a drag has carried it, in slots. */
    private var aim = initial.toFloat()

    /** A finger is on it: arriving doesn't let go. */
    private var held = false

    /** Slots from the first to the last (at least 1): the unit of the arrival check, as in Kyant's catalog. */
    private val span = (count - 1).coerceAtLeast(1)

    val position = Animatable(initial.toFloat(), 0.001f)
    val pressure = Animatable(0f, 0.001f)
    private val pull = Animatable(0f, 0.5f)

    /** How far the bar leans after a dragging finger, for a bar [width] px wide, at most [max] px. */
    fun lean(width: Float, max: Float): Float = rubberBand(pull.value, width, max)

    /** The selection changed: by a finger ([pressed]) it presses and flows; by code (back, a test) it only flows. */
    fun select(index: Int, pressed: Boolean) {
        if (index == target) return
        target = index
        aim = index.toFloat()
        scope.launch {
            if (reducedMotion(coroutineContext)) return@launch position.snapTo(index.toFloat())
            if (pressed) press(1f)
            launch { flow(index.toFloat()) }
            if (pressed) releaseOnArrival()
        }
    }

    /** A finger lands on the capsule, or grabs it [at] a position in slots (a drag begun elsewhere on the bar). */
    fun touch(at: Float = target.toFloat()) {
        held = true
        aim = at.coerceIn(0f, (count - 1).toFloat())
        scope.launch { if (!reducedMotion(coroutineContext)) press(1f) }
    }

    /** The finger lifts without having dragged. */
    fun lift() {
        held = false
        press(0f)
    }

    /** The finger drags [px] along the bar: [slots] in slot terms, negative toward the first. Returns the slot it's nearest. */
    fun drag(slots: Float, px: Float): Int {
        aim = (aim + slots).coerceIn(0f, (count - 1).toFloat())
        val to = aim
        scope.launch {
            if (reducedMotion(coroutineContext)) return@launch position.snapTo(to)
            pull.snapTo(pull.value + px)
            flow(to)
        }
        return nearestSlot(to, count)
    }

    /** The finger lifts after a drag: the capsule settles in the nearest slot, which this returns. */
    fun settle(): Int {
        val index = nearestSlot(aim, count)
        held = false
        target = index
        aim = index.toFloat()
        scope.launch {
            if (reducedMotion(coroutineContext)) return@launch position.snapTo(index.toFloat())
            launch { pull.animateTo(0f, LeanSpring) }
            launch { flow(index.toFloat()) }
            releaseOnArrival()
        }
        return index
    }

    private suspend fun flow(to: Float) {
        position.animateTo(to, FlowSpring)
    }

    /** Lets go once the capsule is within 2.5% of the span from its slot, as Kyant's catalog does. */
    private suspend fun releaseOnArrival() {
        snapshotFlow { position.value }.first { abs(it - target) < 0.025f * span }
        if (!held) press(0f)
    }

    private fun press(to: Float) {
        scope.launch { pressure.animateTo(to, PressSpring) }
    }
}

// Kyant's catalog springs: the capsule slides stiff and critically damped, the press is quick, and the bar's lean
// settles softly.
private val FlowSpring = spring(1f, 1000f, 0.001f)
private val PressSpring = spring(1f, 1000f, 0.001f)
private val LeanSpring = spring(1f, 300f, 0.5f)

/** Animations off (animator duration scale 0): springs would end at once, so skip them rather than jump through them. */
internal fun reducedMotion(context: CoroutineContext): Boolean = context[MotionDurationScale]?.scaleFactor == 0f

/** The slot a drag ends nearest. */
internal fun nearestSlot(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, count - 1)

/** The slot under [x] on a bar [width] px wide with [inset] px gutters, which belong to the end slots beside them. */
internal fun slotAt(x: Float, width: Float, inset: Float, count: Int, rtl: Boolean): Int {
    val along = if (rtl) width - x else x
    return ((along - inset) / ((width - 2 * inset) / count)).toInt().coerceIn(0, count - 1)
}

/** The capsule's position, in slots, that centres it under [x]: where a drag begun off the capsule grabs it. */
internal fun slotsAt(x: Float, width: Float, inset: Float, count: Int, rtl: Boolean): Float {
    val along = if (rtl) width - x else x
    return ((along - inset) / ((width - 2 * inset) / count) - 0.5f).coerceIn(0f, (count - 1).toFloat())
}

/** Kyant's lean: [pull] px of drag moves the bar along, easing out to [max] px once the drag spans its [width]. */
internal fun rubberBand(pull: Float, width: Float, max: Float): Float {
    if (width <= 0f) return 0f
    val f = (pull / width).coerceIn(-1f, 1f)
    return max * sign(f) * EaseOut.transform(abs(f))
}
