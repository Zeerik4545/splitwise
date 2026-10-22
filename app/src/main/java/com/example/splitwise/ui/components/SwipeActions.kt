package com.example.splitwise.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.ui.main.reducedMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A button behind a [SwipeActionsRow]. [description] is its TalkBack label, and the row's custom action. */
class SwipeAction(val label: String, val description: String, val color: Color, val onClick: () -> Unit)

/** One list's swipe rows: at most one is open. Put [closeSwipeActionsOnOutsideTouch] on the list. */
@Stable
class SwipeActionsState {
    internal var openKey by mutableStateOf<Any?>(null)

    /** The row the current touch went down on; rows set it before the list looks. */
    internal var touchedKey: Any? = null
}

@Composable
fun rememberSwipeActionsState() = remember { SwipeActionsState() }

/** On the list holding the rows: a touch anywhere but the open row closes it. */
fun Modifier.closeSwipeActionsOnOutsideTouch(state: SwipeActionsState): Modifier = pointerInput(state) {
    // The Main pass reaches the list after its rows, which marked themselves on the Initial pass.
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        if (state.touchedKey != state.openKey) state.openKey = null
        state.touchedKey = null
    }
}

/**
 * iOS-style swipe actions. Dragging the row toward the start reveals [actions] at its end (mirrored in RTL). Released
 * past half their width it springs open, otherwise closed. Past [fullSwipeAt] (a haptic tick on crossing) it slides
 * out and runs the last action. Tapping an action runs it; tapping the open row closes it. Each action is also a
 * custom accessibility action on the row, for TalkBack and switch access.
 */
@Composable
fun SwipeActionsRow(
    key: Any,
    state: SwipeActionsState,
    actions: List<SwipeAction>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val actionsWidth = with(LocalDensity.current) { ActionWidth.toPx() } * actions.size
    var rowWidth by remember { mutableFloatStateOf(0f) }
    // How far the row is pulled open, in px toward the start.
    var revealed by remember { mutableFloatStateOf(0f) }
    val isRevealed by remember { derivedStateOf { revealed > 0f } }
    var armed by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }

    fun slide(to: Float, velocity: Float = 0f, then: suspend () -> Unit = {}) {
        motion?.cancel()
        motion = scope.launch {
            if (reducedMotion(coroutineContext)) {
                revealed = to
            } else {
                animate(revealed, to, velocity, SwipeSpring) { value, _ -> revealed = value }
            }
            then()
        }
    }

    fun close(velocity: Float = 0f) {
        if (state.openKey == key) state.openKey = null
        slide(0f, velocity)
    }

    // The row normally leaves the list before this; if the action failed, it slides back.
    fun fullSwipe(action: SwipeAction, velocity: Float) = slide(rowWidth, velocity) {
        action.onClick()
        delay(FULL_SWIPE_HOLD_MS)
        close()
    }

    // Another row opened, or the list was touched elsewhere.
    val isOpen = state.openKey == key
    LaunchedEffect(isOpen) { if (!isOpen && revealed > 0f) slide(0f) }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { rowWidth = it.width.toFloat() }
            .pointerInput(key) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    state.touchedKey = key
                }
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    revealed = (revealed + if (rtl) delta else -delta).coerceIn(0f, rowWidth)
                    val crossed = revealed >= fullSwipeAt(rowWidth, actionsWidth)
                    if (crossed != armed) {
                        armed = crossed
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) // both ways, like iOS
                    }
                },
                orientation = Orientation.Horizontal,
                enabled = actions.isNotEmpty(),
                onDragStarted = {
                    motion?.cancel()
                    state.openKey = key
                },
                onDragStopped = { v ->
                    val velocity = if (rtl) v else -v
                    armed = false
                    when (swipeSettle(revealed, actionsWidth, rowWidth)) {
                        SwipeSettle.Closed -> close(velocity)
                        SwipeSettle.Open -> slide(actionsWidth, velocity)
                        SwipeSettle.Full -> fullSwipe(actions.last(), velocity)
                    }
                },
            )
            .semantics(mergeDescendants = true) {
                customActions = actions.map { action -> CustomAccessibilityAction(action.description) { action.onClick(); true } }
            },
    ) {
        if (isRevealed) {
            // The revealed strip at the end, exactly as wide as the pull; one full swipe stretches it across the row.
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                Row(
                    Modifier
                        .fillMaxHeight()
                        .layout { measurable, constraints ->
                            val width = revealed.roundToInt().coerceAtMost(constraints.maxWidth)
                            val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                            layout(width, placeable.height) { placeable.place(0, 0) }
                        },
                ) {
                    actions.forEach { action ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(action.color)
                                .clickable(role = Role.Button) {
                                    close()
                                    action.onClick()
                                }
                                .semantics { contentDescription = action.description },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                action.label,
                                color = contentColorFor(action.color),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
        // offset {} mirrors in RTL, so negative x is always toward the start.
        Box(Modifier.offset { IntOffset(-revealed.roundToInt(), 0) }) {
            content()
            // While open, a tap on the row only closes it.
            if (isRevealed) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { close() } })
        }
    }
}

internal enum class SwipeSettle { Closed, Open, Full }

/** Where a row released [revealed] px open goes: [actionsWidth] is the buttons' width, [rowWidth] the row's. */
internal fun swipeSettle(revealed: Float, actionsWidth: Float, rowWidth: Float): SwipeSettle = when {
    revealed >= fullSwipeAt(rowWidth, actionsWidth) -> SwipeSettle.Full
    revealed >= actionsWidth / 2 -> SwipeSettle.Open
    else -> SwipeSettle.Closed
}

/** The full-swipe point: 60% of the row, and always well past the open buttons (a narrow row can't full-swipe). */
internal fun fullSwipeAt(rowWidth: Float, actionsWidth: Float): Float = maxOf(rowWidth * FULL_SWIPE_FRACTION, actionsWidth * 2)

private const val FULL_SWIPE_FRACTION = 0.6f
private const val FULL_SWIPE_HOLD_MS = 400L
private val ActionWidth = 80.dp
private val SwipeSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
