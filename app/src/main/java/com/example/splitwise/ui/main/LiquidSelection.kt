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
 * [position] is the capsule's slot as a float. A tap presses the selection ([pressure] to 1: the bar swells, the items
 * grow, the capsule turns to glass under a light; [growX] and [growY] puff the capsule out on springs that wobble out
 * of step), flows it to the new slot and lets go once it's nearly there. While it flows, [speed] trails its velocity
 * on a looser spring: the capsule stretches along its travel like a droplet, then squashes as the trail overshoots on
 * arrival. A drag carries it (the bar leans up to 4dp after the finger); on release it settles in the nearest slot.
 *
 * Everything here is read in the layout, layer and draw phases only: a move never recomposes. With animations off
 * (animator duration scale 0) it jumps: no press, no stretch, no lean.
 */
@Stable
internal class LiquidSelection(initial: Int, val count: Int, private val scope: CoroutineScope) {
    /** The slot it's at or flowing to. */
    var target = initial
        private set

    /** Where a drag has carried it, in slots. */
    private var aim = initial.toFloat()

    /** Which way it last travelled, so the trail's overshoot reads as a squash, not another stretch. */
    private var heading = 1f

    /** A finger is on it: arriving doesn't let go. */
    private var held = false

    /** Slots from the first to the last (at least 1): [speed]'s unit, as in Kyant's catalog. */
    private val span = (count - 1).coerceAtLeast(1)

    val position = Animatable(initial.toFloat(), 0.001f)
    val pressure = Animatable(0f, 0.001f)
    val growX = Animatable(0f, 0.001f)
    val growY = Animatable(0f, 0.001f)
    private val trail = Animatable(0f, 0.001f)
    private val pull = Animatable(0f, 0.5f)

    /** Velocity along its travel, in spans a second, trailing the real one on a spring. */
    val speed: Float get() = trail.value * heading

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

    /** A finger lands on the capsule. */
    fun touch() {
        held = true
        aim = target.toFloat()
        scope.launch { if (!reducedMotion(coroutineContext)) press(1f) }
    }

    /** The finger lifts without having dragged. */
    fun lift() {
        held = false
        press(0f)
    }

    /** The finger drags [px] along the bar: [slots] in slot terms, negative toward the first. */
    fun drag(slots: Float, px: Float) {
        aim = (aim + slots).coerceIn(0f, (count - 1).toFloat())
        val to = aim
        scope.launch {
            if (reducedMotion(coroutineContext)) return@launch position.snapTo(to)
            pull.snapTo(pull.value + px)
            flow(to)
        }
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
        position.animateTo(to, FlowSpring) {
            val v = velocity / span
            if (abs(v) > 0.1f) heading = sign(v)
            scope.launch { trail.animateTo(v, TrailSpring) }
        }
    }

    /** Lets go once the capsule is within 2.5% of the span from its slot, as Kyant's catalog does. */
    private suspend fun releaseOnArrival() {
        snapshotFlow { position.value }.first { abs(it - target) < 0.025f * span }
        if (!held) press(0f)
    }

    private fun press(to: Float) {
        scope.launch { pressure.animateTo(to, PressSpring) }
        scope.launch { growX.animateTo(to, GrowXSpring) }
        scope.launch { growY.animateTo(to, GrowYSpring) }
    }
}

// Kyant's catalog springs: the capsule flows stiff and critically damped, the press is quick, the puff wobbles (X
// and Y out of step), the trailing velocity overshoots, and the bar's lean settles softly.
private val FlowSpring = spring(1f, 1000f, 0.001f)
private val PressSpring = spring(1f, 1000f, 0.001f)
private val GrowXSpring = spring(0.6f, 250f, 0.001f)
private val GrowYSpring = spring(0.7f, 250f, 0.001f)
private val TrailSpring = spring(0.5f, 300f, 0.01f)
private val LeanSpring = spring(1f, 300f, 0.5f)

/** Animations off (animator duration scale 0): springs would end at once, so skip them rather than jump through them. */
internal fun reducedMotion(context: CoroutineContext): Boolean = context[MotionDurationScale]?.scaleFactor == 0f

/**
 * The droplet: at [speed] spans a second along its travel the capsule grows longer, by up to 25% ([dropletLength]), and
 * thinner, by up to 20% ([dropletThickness]). A negative speed (the trail overshooting on arrival) squashes it instead.
 */
internal fun dropletLength(speed: Float): Float = 1f / (1f - (speed * 0.075f).coerceIn(-0.2f, 0.2f))

internal fun dropletThickness(speed: Float): Float = 1f - (speed * 0.025f).coerceIn(-0.2f, 0.2f)

/** The capsule's scale along a [side] px long: [grow] px more at full [puff], times the droplet's [stretch]. */
internal fun capsuleScale(puff: Float, grow: Float, side: Float, stretch: Float): Float =
    if (side <= 0f) 1f else (1f + puff * grow / side) * stretch

/** The slot a drag ends nearest. */
internal fun nearestSlot(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, count - 1)

/** The slot under [x] on a bar [width] px wide with [inset] px gutters, which belong to the end slots beside them. */
internal fun slotAt(x: Float, width: Float, inset: Float, count: Int, rtl: Boolean): Int {
    val along = if (rtl) width - x else x
    return ((along - inset) / ((width - 2 * inset) / count)).toInt().coerceIn(0, count - 1)
}

/** Kyant's lean: [pull] px of drag moves the bar along, easing out to [max] px once the drag spans its [width]. */
internal fun rubberBand(pull: Float, width: Float, max: Float): Float {
    if (width <= 0f) return 0f
    val f = (pull / width).coerceIn(-1f, 1f)
    return max * sign(f) * EaseOut.transform(abs(f))
}
