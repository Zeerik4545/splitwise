package com.example.splitwise.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.example.splitwise.theme.ContinuousShape
import kotlinx.coroutines.flow.first
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val MenuRadius = 26.dp
private val MenuShape = ContinuousShape(MenuRadius) // clamps to a capsule on an anchor-sized panel: the morph's start
private val MenuItemShape = ContinuousShape(MenuRadius - 8.dp) // concentric with the panel, 8dp in
private val MenuGutter = 16.dp
private val MenuGap = 8.dp
private val MenuRise = 8.dp

/**
 * Neutral glass carrying body text in onSurface and muted text in onSurface at 0.75: at 0.82 the surface keeps the
 * muted text >= 4.5:1 over anything (light theme over solid ink 6.2:1, dark over white 5.0:1), the main text far more.
 */
private const val MenuSurfaceAlpha = 0.82f
private const val MutedAlpha = 0.75f

// Out of the anchor with a slight overshoot (2%) that settles in about a quarter second; back into it without one.
private val MenuOpenSpring = spring(dampingRatio = 0.78f, stiffness = 380f, visibilityThreshold = 0.001f)
private val MenuCloseSpring = spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = 0.001f)

/** Where [GlassMenu]s draw: [GlassOverlayHost] puts the open one above its content. */
@Stable
internal class GlassOverlays {
    internal var overlay by mutableStateOf<(@Composable (Backdrop) -> Unit)?>(null)
}

private val LocalGlassOverlays = staticCompositionLocalOf<GlassOverlays?> { null }

/**
 * Hosts the [GlassMenu]s opened anywhere in [content]: they draw above all of it (top bars and floating chrome too)
 * in the same window, so their glass samples [backdrop], the content's. While one shows, the content is hidden from
 * accessibility services, as behind a dialog.
 */
@Composable
internal fun GlassOverlayHost(backdrop: Backdrop, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val overlays = remember { GlassOverlays() }
    val overlay = overlays.overlay
    Box(modifier) {
        Box(Modifier.fillMaxSize().then(if (overlay != null) Modifier.semantics { hideFromAccessibility() } else Modifier)) {
            CompositionLocalProvider(LocalGlassOverlays provides overlays) { content() }
        }
        overlay?.invoke(backdrop)
    }
}

/** The control a [GlassMenu] grows out of: give it [glassMenuAnchor]. Keyboard focus goes back to it on close. */
@Stable
internal class GlassMenuAnchor {
    internal var coordinates: LayoutCoordinates? = null
    internal val focus = FocusRequester()
}

@Composable
internal fun rememberGlassMenuAnchor(): GlassMenuAnchor = remember { GlassMenuAnchor() }

internal fun Modifier.glassMenuAnchor(anchor: GlassMenuAnchor): Modifier =
    onPlaced { anchor.coordinates = it }.focusRequester(anchor.focus)

/**
 * A Liquid Glass menu that morphs out of its [anchor], as iOS 26's: the panel grows from the anchor's bounds and
 * capsule to its own rounded rect on a spring, its items fading and rising in a beat later; closing reverses it.
 * It blurs and bends what's beneath (Android 12+; opaque below). A tap outside, Back or picking an item closes it
 * ([onDismissRequest]); with animations off it simply appears and goes.
 *
 * It draws in the nearest [GlassOverlayHost] (the shell's), in the same window, so the glass has something to sample.
 * Outside one (a screen on its own, as in tests) it falls back to a full-window popup over plain glass.
 * [title] names the pane for TalkBack. Fill it with [GlassMenuItem]s, after a [GlassMenuCaption] if it needs one.
 */
@Composable
internal fun GlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchor: GlassMenuAnchor,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val morph = remember { Animatable(0f, visibilityThreshold = 0.001f) }
    val shown by remember { derivedStateOf { morph.value > 0f } }
    if (!expanded && !shown) return
    val open by rememberUpdatedState(expanded)
    val currentTitle by rememberUpdatedState(title)
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val items by rememberUpdatedState(content)
    val panel = remember(anchor) {
        @Composable { backdrop: Backdrop -> GlassMenuPanel(open, morph, anchor, currentTitle, { currentDismiss() }, backdrop, items) }
    }
    val host = LocalGlassOverlays.current
    if (host != null) {
        DisposableEffect(host, panel) {
            host.overlay = panel
            onDispose { if (host.overlay === panel) host.overlay = null }
        }
    } else {
        Popup(popupPositionProvider = WindowOrigin, onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
            panel(emptyBackdrop())
        }
    }
}

/**
 * The open menu over the whole host: a clear scrim that closes it on a touch (which goes no further), the glass, and
 * the items. The glass is laid out each frame of the morph between the anchor's bounds and the menu's; the items sit
 * at the menu's place, clipped to the glass. [morph] is read in layout only.
 */
@Composable
private fun GlassMenuPanel(
    expanded: Boolean,
    morph: Animatable<Float, AnimationVector1D>,
    anchor: GlassMenuAnchor,
    title: String,
    onDismissRequest: () -> Unit,
    backdrop: Backdrop,
    content: @Composable ColumnScope.() -> Unit,
) {
    val close by rememberUpdatedState(onDismissRequest)
    val focus = remember { FocusRequester() }
    // This layout's own coordinates, once placed: the anchor's bounds are taken relative to them.
    var origin by remember { mutableStateOf<LayoutCoordinates?>(null) }
    LaunchedEffect(expanded) {
        if (expanded) {
            snapshotFlow { origin }.first { it != null } // grow from where the anchor really is
            focus.requestFocus() // the first item, for keyboard users (touch mode has no focus to move)
        }
        val to = if (expanded) 1f else 0f
        if (reducedMotion(coroutineContext)) morph.snapTo(to) else morph.animateTo(to, if (expanded) MenuOpenSpring else MenuCloseSpring)
        if (!expanded && anchor.coordinates?.isAttached == true) anchor.focus.requestFocus()
    }
    BackHandler(enabled = expanded) { close() }
    Box(Modifier.fillMaxSize()) {
        if (expanded) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); close() } })
        }
        Layout(
            content = {
                Box(Modifier.liquidGlass(backdrop, MenuShape, surfaceAlpha = MenuSurfaceAlpha))
                Column(
                    Modifier
                        .then(
                            if (expanded) Modifier.semantics { paneTitle = title; isTraversalGroup = true; dismiss { close(); true } }
                            else Modifier.clearAndSetSemantics {}, // going: nothing left to find or press
                        )
                        .focusRequester(focus)
                        .focusProperties { onExit = { if (expanded) cancelFocusChange() } } // keyboard focus stays in
                        .focusGroup()
                        .widthIn(min = 200.dp, max = 280.dp)
                        .width(IntrinsicSize.Max)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    content = content,
                )
            },
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).onPlaced { origin = it },
        ) { (glass, items), constraints ->
            val self = origin
            val from = anchor.coordinates
            if (self == null || from == null || !self.isAttached || !from.isAttached) return@Layout layout(constraints.maxWidth, constraints.maxHeight) {}
            val start = Rect(from.positionOnScreen() - self.positionOnScreen(), from.size.toSize())
            val space = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
            val gutter = MenuGutter.toPx()
            val gap = MenuGap.toPx()
            val room = max(space.height - gutter - start.bottom - gap, start.top - gap - gutter)
            val menu = items.measure(Constraints(maxWidth = (space.width - 2 * gutter).toInt().coerceAtLeast(0), maxHeight = room.toInt().coerceAtLeast(0)))
            val end = menuBounds(start, Size(menu.width.toFloat(), menu.height.toFloat()), space, gutter, gap)
            val p = morph.value
            val now = lerp(start, end, p)
            val panel = glass.measure(Constraints.fixed(now.width.roundToInt().coerceAtLeast(0), now.height.roundToInt().coerceAtLeast(0)))
            // The items come in over the second half of the growth, rising into place.
            val shown = ((p - 0.4f) / 0.6f).coerceIn(0f, 1f)
            val x = end.left.roundToInt()
            val y = (end.top + (1f - shown) * MenuRise.toPx()).roundToInt()
            val clip = PanelClip(now.translate(-x.toFloat(), -y.toFloat()))
            layout(constraints.maxWidth, constraints.maxHeight) {
                panel.place(now.left.roundToInt(), now.top.roundToInt())
                menu.placeWithLayer(x, y) {
                    alpha = shown
                    shape = clip
                    this.clip = true
                }
            }
        }
    }
}

/**
 * Where a menu of [size] opens for an [anchor] in a [space]-sized area (px, the anchor in the area's coordinates):
 * [gap] under the anchor, or above it when it only fits there (or there's more room there); its right edge on the
 * anchor's when the anchor sits in the right half (a ⋮, the currency pill), else its left edge on the anchor's; and
 * kept [gutter] inside the area.
 */
internal fun menuBounds(anchor: Rect, size: Size, space: Size, gutter: Float, gap: Float): Rect {
    val below = space.height - gutter - anchor.bottom - gap
    val above = anchor.top - gap - gutter
    val top = if (size.height <= below || below >= above) anchor.bottom + gap else anchor.top - gap - size.height
    val left = if (anchor.center.x > space.width / 2) anchor.right - size.width else anchor.left
    return Rect(
        Offset(
            left.coerceIn(gutter, max(gutter, space.width - gutter - size.width)),
            top.coerceIn(gutter, max(gutter, space.height - gutter - size.height)),
        ),
        size,
    )
}

/** The glass's current outline in the items' coordinates, so the items show only inside it while it morphs. */
private class PanelClip(private val rect: Rect) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(
        Path().apply {
            addOutline(MenuShape.createOutline(rect.size, layoutDirection, density))
            translate(rect.topLeft)
        },
    )
}

/** Puts the fallback popup at its window's corner: the panel places itself. */
private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset.Zero
}

/**
 * A [GlassMenu] row, 48dp or more, lit and swelling slightly under a finger ([liquidPress]) instead of a grey ripple.
 * [selected] makes it one of a set of choices (a radio button to TalkBack): the chosen one sits in an orange capsule,
 * like the tab bar's selection, with a check. [detail] is a muted second line.
 */
@Composable
internal fun GlassMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val press = rememberLiquidPress()
    val on = selected == true
    val haptics = LocalHapticFeedback.current
    // iOS's selection tick as the pick lands (the system's touch-feedback setting can turn it off).
    val pick = {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onClick()
    }
    val ink = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        on -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .heightIn(min = 48.dp)
            .liquidPress(press, MenuItemShape)
            .then(if (on) Modifier.background(scheme.primaryContainer) else Modifier)
            .then(
                if (selected == null) Modifier.clickable(enabled = enabled, interactionSource = null, indication = press, role = Role.Button, onClick = pick)
                else Modifier.selectable(on, enabled = enabled, interactionSource = null, indication = press, role = Role.RadioButton, onClick = pick),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = ink)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = ink.alpha * MutedAlpha))
        }
        if (on) Icon(Icons.Default.Check, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
    }
}

/** A muted, non-interactive note in a [GlassMenu] (say, why the choice is final). */
@Composable
internal fun GlassMenuCaption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = MutedAlpha),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}
