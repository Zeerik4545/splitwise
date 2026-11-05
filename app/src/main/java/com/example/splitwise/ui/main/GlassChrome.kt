package com.example.splitwise.ui.main

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.nav_show_tabs
import com.example.splitwise.resources.search_clear
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/** Pill height plus its bottom margin: the space below a screen's last item so it can scroll clear of the pill. */
internal val GlassBarReserve: Dp = 64.dp + 12.dp + 16.dp

/** Where a [GlassFab] floats, aligned to the bottom end: 16dp above the tab pill (pill margin 16 + pill 64 + gap 16). */
internal val GlassFabPadding = PaddingValues(end = 24.dp, bottom = 16.dp + 64.dp + 16.dp)

/**
 * Bottom padding every scrolling screen adds inside its scroll so its last item can scroll clear of the
 * floating tab pill: [GlassBarReserve] while the pill shows, 0 where it's hidden (composers, outside the shell).
 */
val LocalBottomGlassPadding = compositionLocalOf { 0.dp }

/**
 * Frosted glass for floating chrome only (never content). Blurs what scrolls beneath on Android 12+;
 * older devices get the solid [fallback]. The tint stays opaque enough that icons keep >= 3:1 and
 * text >= 4.5:1 whatever passes underneath.
 */
@Composable
internal fun glassStyle(tintAlpha: Float? = null): HazeStyle {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val base = if (dark) scheme.surfaceContainerHigh else scheme.surface
    return HazeStyle(
        backgroundColor = scheme.surface,
        tint = HazeTint(base.copy(alpha = tintAlpha ?: if (dark) 0.78f else 0.80f)),
        blurRadius = 24.dp,
        noiseFactor = 0.05f,
        fallbackTint = HazeTint(base),
    )
}

/**
 * The glass edge: a thin rim, brighter on top, like light catching a lens. On the white light-theme ground a
 * white rim vanishes, so light uses the outline colour fading down instead.
 */
@Composable
private fun glassRim(): Brush {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    return if (dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))
    } else {
        Brush.verticalGradient(listOf(scheme.outlineVariant, scheme.outlineVariant.copy(alpha = 0.45f)))
    }
}

/**
 * iOS's tertiary system fill, for controls that sit in the page rather than float over it (search fields, segment
 * tracks, capsules). As Apple's HIG has it, Liquid Glass is only for the floating layer: bars, the FAB, docks, menus.
 * Placeholder and icon ink on it is onSurfaceVariant, >= 5:1 in both themes.
 */
@Composable
internal fun contentFill(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.surface.luminance() < 0.5f) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh
}

/**
 * The ground under controls pinned over a scrolling list (a search field, segments): the page colour, so rows pass
 * under them out of sight, softening over the last [fade] the way iOS's scroll edge effect does. Put it before the
 * header's padding so it covers that too.
 */
@Composable
internal fun Modifier.scrollEdge(fade: Dp = 8.dp): Modifier {
    val ground = MaterialTheme.colorScheme.background
    return drawBehind {
        val solid = (1f - fade.toPx() / size.height).coerceIn(0f, 1f)
        drawRect(Brush.verticalGradient(0f to ground, solid to ground, 1f to ground.copy(alpha = 0f)))
    }
}

/** The content Liquid Glass samples. Put [com.kyant.backdrop.backdrops.layerBackdrop] on it; glass must sit outside it. */
@Composable
internal fun rememberGlassBackdrop(): LayerBackdrop {
    val ground = MaterialTheme.colorScheme.background
    return rememberLayerBackdrop {
        drawRect(ground)
        drawContent()
    }
}

/**
 * Liquid Glass: what passes beneath is bent at the edges (lens, Android 13+), lightly blurred and saturated
 * (Android 12+), under a translucent surface. Without blur (below 12) the surface turns opaque so text stays legible.
 *
 * Neutral glass (no [tint]) carries onSurface text and icons: its surface (light 0.6, dark 0.7) keeps that >= 4.5:1
 * even over solid ink (light) or white (dark). A [tint] makes prominent glass for the primary action; at 0.75 its
 * on-colour icon keeps >= 3:1 over any backdrop. [surfaceAlpha] overrides either default when the content needs more.
 * [press] makes the glass swell under a finger; pass the same [LiquidPress] as the control's indication for the light.
 * [layer] instead is for a control that moves its glass itself (the [LiquidSelection] bars).
 */
@Composable
internal fun Modifier.liquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color? = null,
    surfaceAlpha: Float? = null,
    press: LiquidPress? = null,
    layer: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val opaque = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val surface = when {
        tint != null -> tint.copy(alpha = if (opaque) 1f else surfaceAlpha ?: 0.75f)
        dark -> scheme.surfaceContainerHigh.copy(alpha = if (opaque) 1f else surfaceAlpha ?: 0.7f)
        else -> scheme.surface.copy(alpha = if (opaque) 1f else surfaceAlpha ?: 0.6f)
    }
    val glass = drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(4.dp.toPx())
            lens(16.dp.toPx(), 32.dp.toPx())
        },
        // The swell goes through the library's layer block, so it also un-scales what the lens samples.
        layerBlock = if (press != null) {{ swell(press) }} else layer,
        onDrawSurface = {
            // Hue keeps the backdrop's light and shade but takes the tint's colour, so tinted glass still looks like glass.
            if (tint != null) drawRect(tint, blendMode = BlendMode.Hue)
            drawRect(surface)
        },
    )
    val rimmed = if (tint == null) glass.border(1.dp, glassRim(), shape) else glass
    return if (press != null) rimmed.followPointer(press) else rimmed
}

/**
 * Liquid Glass's touch response (iOS's interactive glass), in place of a ripple: under a finger the control swells and
 * brightens, and a soft white light rises under the finger and follows it; on release it springs back a little past
 * rest and the light fades. Keyboard focus (keyboard navigation only, not a text field being typed in) lifts it
 * halfway. With animations off (animator duration scale 0) it doesn't swell; the light alone shows.
 *
 * One per control, in two places: the swell upstream of the control's surface (`liquidGlass(press = ...)`, or
 * [liquidPress] for a capsule that isn't glass), and the light as the `indication` of its clickable or selectable,
 * where it draws between the surface and the content. Disabled controls emit no presses, so they don't react.
 * Progress and finger are state read only in the layer and draw phases: a drag never recomposes.
 *
 * Not [touch]: keyboard focus only, for the items of a [LiquidSelection] bar, whose selection answers the finger.
 */
@Stable
internal class LiquidPress(internal val touch: Boolean = true) : IndicationNodeFactory {
    internal val progress = Animatable(0f, visibilityThreshold = 0.001f)
    internal var position by mutableStateOf(Offset.Unspecified)
    internal var still = false

    override fun create(interactionSource: InteractionSource): DelegatableNode = LiquidLightNode(this, interactionSource)
    override fun equals(other: Any?) = this === other
    override fun hashCode() = System.identityHashCode(this)
}

@Composable
internal fun rememberLiquidPress(touch: Boolean = true): LiquidPress = remember(touch) { LiquidPress(touch) }

/**
 * The swell for a control that isn't glass (a capsule on the page or the ink panel). Put it before the control's
 * background: it clips to [shape] like `clip`. Give the control's clickable `indication = press` for the light.
 */
internal fun Modifier.liquidPress(press: LiquidPress, shape: Shape): Modifier =
    graphicsLayer {
        swell(press)
        this.shape = shape
        clip = true
    }.followPointer(press)

/**
 * Scale at press [progress]: [grow] along the [longerSide], at most 8%, so a 40dp button swells 8% and a full-width one
 * about 1%. [progress] overshoots both ways on its spring, so the release dips just under 1 before settling.
 */
internal fun liquidSwell(progress: Float, longerSide: Float, grow: Float, still: Boolean): Float =
    if (still || longerSide <= 0f) 1f else 1f + progress * (grow / longerSide).coerceAtMost(0.08f)

private fun GraphicsLayerScope.swell(press: LiquidPress) {
    val scale = liquidSwell(press.progress.value, size.maxDimension, 4.dp.toPx(), press.still)
    scaleX = scale
    scaleY = scale
}

/** Kyant's catalog spring for its interactive glass: soft enough to overshoot on the way back. */
private val LiquidSpring = spring(dampingRatio = 0.5f, stiffness = 300f, visibilityThreshold = 0.001f)

/** Keeps the light under the finger. Initial pass, nothing consumed: clickables and scrolling parents still get every event. */
private fun Modifier.followPointer(press: LiquidPress): Modifier = pointerInput(press) {
    awaitPointerEventScope {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
            if (change.pressed) press.position = change.position
        }
    }
}

/**
 * The light, as Kyant's catalog draws it: a white wash and a radial glow (full to half its radius, gone at 1.5x the
 * control's short side, at most 72dp so a menu panel lights an item, not the lot) at the finger, both added (Plus) so
 * it lifts ink and tints alike and never greys. Its brush is centred at zero and translated, so it's built once per
 * size, not per frame.
 */
private class LiquidLightNode(private val press: LiquidPress, private val source: InteractionSource) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var radius = 0f
    private var light: Brush? = null

    override fun onAttach() {
        coroutineScope.launch {
            var pressed = false
            var focused = false
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        if (!press.touch) return@collect
                        pressed = true
                        press.position = interaction.pressPosition
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                    is FocusInteraction.Focus -> focused = currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard
                    is FocusInteraction.Unfocus -> focused = false
                    else -> return@collect
                }
                // Animations off: springs end at once, so skip the swell rather than jump it.
                press.still = reducedMotion(coroutineContext)
                launch { press.progress.animateTo(if (pressed) 1f else if (focused) 0.5f else 0f, LiquidSpring) }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val p = press.progress.value.coerceIn(0f, 1f)
        if (p > 0f) {
            val r = min(size.minDimension, 48.dp.toPx()) * 1.5f
            val brush = light.takeIf { r == radius } ?: liquidGlow(r).also { light = it; radius = r }
            val at = press.position
            val x = if (at.isSpecified) at.x.coerceIn(0f, size.width) else size.width / 2
            val y = if (at.isSpecified) at.y.coerceIn(0f, size.height) else size.height / 2
            drawLiquidLight(brush, r, Offset(x, y), p)
        }
        drawContent()
    }
}

private fun liquidGlow(radius: Float): Brush = Brush.radialGradient(
    0f to Color.White,
    0.5f to Color.White,
    0.75f to Color.White.copy(alpha = 0.5f),
    1f to Color.White.copy(alpha = 0f),
    center = Offset.Zero,
    radius = radius,
)

private fun DrawScope.drawLiquidLight(glow: Brush, radius: Float, at: Offset, progress: Float) {
    drawRect(Color.White, alpha = 0.08f * progress, blendMode = BlendMode.Plus)
    translate(at.x, at.y) { drawCircle(glow, radius = radius, center = Offset.Zero, alpha = 0.15f * progress, blendMode = BlendMode.Plus) }
}

/**
 * Floating icon-only tab bar on Liquid Glass. The selected tab sits in an orange capsule that flows between tabs
 * ([LiquidSelection]): the bar pops under the tap, and the capsule can be dragged. Each tab keeps its name in
 * semantics (TalkBack, tests) and is a 48dp+ target.
 *
 * [minimized] ([TabBarMinimize]) folds it, as iOS 26 does on scrolling down: the glass shrinks on a spring to a 64dp
 * circle at the start holding the selected tab's icon, the other tabs fading as it goes; a tap there ([onExpand])
 * springs it open. With animations off it just swaps.
 */
@Composable
internal fun GlassTabBar(
    backdrop: Backdrop,
    selected: TopLevelTab,
    onSelect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
    minimized: Boolean = false,
    onExpand: () -> Unit = {},
) {
    val tabs = TopLevelTab.entries
    val labels = tabs.map { stringResource(it.label) }
    val fold = remember { Animatable(if (minimized) 1f else 0f, visibilityThreshold = 0.001f) }
    LaunchedEffect(minimized) {
        val to = if (minimized) 1f else 0f
        if (reducedMotion(coroutineContext)) fold.snapTo(to) else fold.animateTo(to, FoldSpring)
    }
    // Read in composition only as they flip, not every frame of the fold.
    val folded by remember { derivedStateOf { fold.value >= 1f } }
    val open by remember { derivedStateOf { fold.value <= 0f } }
    Box(modifier.padding(horizontal = 24.dp).fillMaxWidth().height(64.dp)) {
        // Folded all the way, the bar goes: the circle below carries its own glass, and the content beside it takes touches.
        if (!(minimized && folded)) {
            LiquidSelectionBar(
                backdrop = backdrop,
                count = tabs.size,
                selected = tabs.indexOf(selected),
                onSelect = { onSelect(tabs[it]) },
                inset = 6.dp,
                swell = 16.dp,
                modifier = Modifier.fillMaxSize().then(if (minimized) Modifier.clearAndSetSemantics {} else Modifier),
                // Icon-only: the name stays in semantics, so TalkBack (and tests) still read "Activity" etc.
                itemModifier = { Modifier.fillMaxHeight().semantics { text = AnnotatedString(labels[it]) } },
                fold = { fold.value },
            ) { index, ink ->
                Icon(tabs[index].icon, contentDescription = null, tint = ink)
            }
        }
        if (minimized || !open) {
            val press = rememberLiquidPress()
            val description = stringResource(Res.string.nav_show_tabs, stringResource(selected.label))
            Box(
                Modifier
                    .size(64.dp)
                    .graphicsLayer { alpha = fold.value.coerceIn(0f, 1f) }
                    .then(if (minimized && folded) Modifier.liquidGlass(backdrop, CircleShape, press = press) else Modifier)
                    .clip(CircleShape)
                    .then(
                        if (minimized) {
                            Modifier
                                .clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onExpand)
                                .semantics { contentDescription = description }
                        } else {
                            Modifier.clearAndSetSemantics {}
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(selected.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** The tab bar folding and opening: a touch of overshoot, settled in about a third of a second. */
private val FoldSpring = spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = 0.001f)

/**
 * iOS 26's `tabBarMinimizeBehavior(.onScrollDown)` for [GlassTabBar]: give the content [minimizeOnScroll]. A finger
 * scrolling the page on (down it) for [travel] px minimizes the bar; scrolling back as far restores it. Only scrolling
 * under a finger counts, so TalkBack's and tests' scroll actions, and scrolling by code, leave the bar as it is.
 */
@Stable
internal class TabBarMinimize(private val travel: Float) : NestedScrollConnection {
    var minimized by mutableStateOf(false)
    internal var touching = false

    /** Scrolled so far in one direction: negative is on down the page. */
    private var run = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (touching && dy != 0f) {
            run = if ((dy < 0f) == (run < 0f)) run + dy else dy // a turn starts the count again
            if (run <= -travel) minimized = true else if (run >= travel) minimized = false
        }
        return Offset.Zero
    }
}

/** Watches the content's scrolling (and whether a finger is on it) for [state]; consumes nothing. */
internal fun Modifier.minimizeOnScroll(state: TabBarMinimize): Modifier =
    nestedScroll(state).pointerInput(state) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.touching = true
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
            } finally {
                state.touching = false
            }
        }
    }

/**
 * Two or more text segments, iOS's segmented control: a filled track (it sits in the page, so no glass) with a raised
 * thumb that slides between them like the tab bar's selection.
 */
@Composable
internal fun GlassSegmentedRow(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidSelectionBar(
        backdrop = null,
        count = options.size,
        selected = selected,
        onSelect = onSelect,
        inset = 4.dp,
        swell = 4.dp,
        modifier = modifier.fillMaxWidth(),
        itemModifier = { Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp) },
    ) { index, ink ->
        Text(options[index], style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/**
 * [count] equal slots on a capsule with a selection that flows between them, as iOS 26's tab bar: see
 * [LiquidSelection]. A tap selects at once (the motion is only visual) with iOS's selection tick, if the system's
 * touch feedback is on; the capsule also drags, settling on release.
 * Under a press the bar [swell]s that much, items and all, while the capsule only slides; [inset] is the gutter round
 * the slots. Layers, bottom to top: the track (with the light riding on the capsule), the capsule, the items in [ink].
 * On a [backdrop] the track is glass and the capsule orange (the tab bar); without one (a control in the page) the
 * track is [contentFill] and the capsule a raised thumb, as iOS's segmented control. [fold] (the tab bar's minimize, 0
 * to 1) narrows the track to a circle at the start, the bar's height across, and fades the capsule and items.
 */
@Composable
private fun LiquidSelectionBar(
    backdrop: Backdrop?,
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    inset: Dp,
    swell: Dp,
    modifier: Modifier,
    itemModifier: (index: Int) -> Modifier,
    fold: () -> Float = { 0f },
    item: @Composable (index: Int, ink: Color) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val selection = remember(count) { LiquidSelection(selected, count, scope) }
    // Back, a test, any change not made here: it flows without the press. Unchanged (first composition), it stays put.
    LaunchedEffect(selection, selected) { selection.select(selected, pressed = false) }
    val settled by rememberUpdatedState<(Int) -> Unit> { if (it != selected) onSelect(it) }
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scheme = MaterialTheme.colorScheme
    val fill = contentFill()
    val track = if (backdrop != null) {
        Modifier.liquidGlass(backdrop, CircleShape, layer = { swellBar(selection, swell) })
    } else {
        Modifier
            .graphicsLayer {
                swellBar(selection, swell)
                shape = CircleShape
                clip = true
            }
            .background(fill)
    }
    // iOS's thumb: white on the light track; in the dark, a step lighter than the track (text on it stays >= 6:1).
    val thumb = when {
        backdrop != null -> scheme.primaryContainer
        scheme.surface.luminance() < 0.5f -> lerp(fill, scheme.onSurface, 0.22f)
        else -> scheme.surface
    }
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .layout { measurable, constraints ->
                    val width = constraints.maxWidth + (constraints.maxHeight - constraints.maxWidth) * fold()
                    val placeable = measurable.measure(Constraints.fixed(width.roundToInt().coerceAtLeast(0), constraints.maxHeight))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.placeRelative(0, 0) }
                }
                .then(track)
                .drawWithCache {
                    val radius = min(size.minDimension, 48.dp.toPx()) * 1.5f
                    val glow = liquidGlow(radius)
                    val gutter = inset.toPx()
                    onDrawBehind {
                        val p = selection.pressure.value.coerceIn(0f, 1f)
                        if (p > 0f) {
                            val x = gutter + (selection.position.value + 0.5f) * (size.width - 2 * gutter) / count
                            drawLiquidLight(glow, radius, Offset(if (rtl) size.width - x else x, size.height / 2), p)
                        }
                    }
                },
        )
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    swellBar(selection, swell)
                    alpha = (1f - fold()).coerceIn(0f, 1f)
                }
                .pointerInput(selection, rtl) { dragCapsule(selection, inset.toPx(), rtl, haptics) { settled(it) } }
                .padding(inset),
        ) {
            LiquidCapsule(selection, thumb, raised = backdrop == null, Modifier.matchParentSize())
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                repeat(count) { index ->
                    val isSelected = index == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .selectable(
                                selected = isSelected,
                                interactionSource = null,
                                indication = rememberLiquidPress(touch = false),
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    selection.select(index, pressed = true)
                                    onSelect(index)
                                },
                            )
                            .then(itemModifier(index)),
                        contentAlignment = Alignment.Center,
                    ) {
                        item(index, if (isSelected && backdrop != null) scheme.onPrimaryContainer else scheme.onSurface)
                    }
                }
            }
        }
    }
}

/** The bar and its items swell together under the press ([liquidSwell], 8% at most) and lean after a dragging finger. */
private fun GraphicsLayerScope.swellBar(selection: LiquidSelection, swell: Dp) {
    val scale = liquidSwell(selection.pressure.value, size.maxDimension, swell.toPx(), still = false)
    scaleX = scale
    scaleY = scale
    translationX = selection.lean(size.width, 4.dp.toPx())
}

/** The capsule, placed at the selection's slot in the layout phase: it slides, never changing shape. [raised]: a soft shadow. */
@Composable
private fun LiquidCapsule(selection: LiquidSelection, color: Color, raised: Boolean, modifier: Modifier) {
    Box(
        modifier
            .layout { measurable, constraints ->
                val slot = constraints.maxWidth.toFloat() / selection.count
                val capsule = measurable.measure(Constraints.fixed(slot.roundToInt(), constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    capsule.placeRelative((selection.position.value * slot).roundToInt(), 0)
                }
            }
            .then(if (raised) Modifier.shadow(2.dp, CircleShape) else Modifier)
            .background(color, CircleShape),
    )
}

/**
 * A finger landing on the capsule presses it; dragged, the capsule follows (as in Kyant's catalog), ticking as it
 * passes into each slot like iOS's segmented control, and on release settles in the nearest slot, which [onSettle]
 * gets. A drag begun elsewhere on the bar pulls the capsule under the finger first, then carries it the same way.
 * Taps aren't consumed, so the tab under the finger still gets its click (the capsule flows there); a drag is, which
 * cancels that click.
 */
private suspend fun PointerInputScope.dragCapsule(
    selection: LiquidSelection,
    inset: Float,
    rtl: Boolean,
    haptics: HapticFeedback,
    onSettle: (Int) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat()
        val onCapsule = slotAt(down.position.x, width, inset, selection.count, rtl) == selection.target
        val slot = (width - 2 * inset) / selection.count
        val along = if (rtl) -1f else 1f
        var nearest = selection.target
        fun drag(px: Float) {
            val now = selection.drag(px * along / slot, px)
            if (now != nearest) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            nearest = now
        }
        // Off the capsule, wait for the slop before grabbing: a tap there is the tab's click, which flows on its own.
        if (onCapsule) selection.touch()
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            if (!onCapsule) selection.touch(slotsAt(change.position.x - over, width, inset, selection.count, rtl))
            drag(over)
        }
        if (start == null) return@awaitEachGesture if (onCapsule) selection.lift() else Unit
        horizontalDrag(start.id) { change ->
            drag(change.positionChange().x) // before consume(): a consumed change reads as no movement
            change.consume()
        }
        onSettle(selection.settle())
    }
}

/**
 * Search field on a filled capsule ([contentFill]), as iOS's in-page search bar; it lights and swells under a finger
 * like the glass controls. Pinned over a list, give its container [scrollEdge]. The placeholder is the field's name,
 * so it is the label TalkBack and tests find.
 */
@Composable
internal fun GlassSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val presses = remember { MutableInteractionSource() }
    val press = rememberLiquidPress()
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, contentDescription = stringResource(Res.string.search_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedPlaceholderColor = ink,
            unfocusedPlaceholderColor = ink,
            focusedLeadingIconColor = ink,
            unfocusedLeadingIconColor = ink,
            focusedTrailingIconColor = ink,
            unfocusedTrailingIconColor = ink,
        ),
        interactionSource = presses,
        modifier = modifier.fillMaxWidth().liquidPress(press, CircleShape).background(contentFill()).indication(presses, press),
    )
}

/**
 * A screen's main action as an [icon] on orange-tinted glass that swells under a finger. Icon-only: [label] (what it
 * does, e.g. "New group") stays in semantics for TalkBack and tests. Place it with [GlassFabPadding].
 */
@Composable
internal fun GlassFab(
    backdrop: Backdrop,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Add,
) {
    val press = rememberLiquidPress()
    Box(
        modifier = modifier
            .size(56.dp)
            .liquidGlass(backdrop, CircleShape, tint = MaterialTheme.colorScheme.primary, press = press)
            .clip(CircleShape)
            .clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onClick)
            .semantics { text = AnnotatedString(label) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/**
 * A screen's primary action as prominent (orange-tinted) Liquid Glass: a 56dp capsule floating over the scrolling
 * content. Its label needs 4.5:1, so the tint is nearly opaque (light 0.96, dark 0.75) and the glass shows at the rim
 * and in the press. Disabled, it's neutral glass with a dimmed label.
 */
@Composable
internal fun GlassButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val press = rememberLiquidPress()
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .liquidGlass(
                backdrop,
                CircleShape,
                tint = if (enabled) scheme.primary else null,
                surfaceAlpha = if (!enabled) 0.9f else if (dark) 0.75f else 0.96f,
                press = press,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, interactionSource = null, indication = press, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f)) {
            ProvideTextStyle(MaterialTheme.typography.titleSmall, content = { content() })
        }
    }
}

/**
 * Round glass button for top bars (close, back, more), like Liquid Glass toolbar buttons: a 40dp lens with a rim
 * and soft shadow in a 48dp target, swelling under a finger. No backdrop to bend up there, so it samples nothing.
 * [inContent]: it sits in the page (beside a search field, say), so it's a [contentFill] circle instead of glass.
 */
@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    inContent: Boolean = false,
) {
    val press = rememberLiquidPress()
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(40.dp)
                .then(
                    if (inContent) Modifier.liquidPress(press, CircleShape).background(contentFill())
                    else Modifier.liquidGlass(emptyBackdrop(), CircleShape, press = press),
                )
                .clip(CircleShape)
                .clickable(enabled = enabled, interactionSource = null, indication = press, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * A screen action as a 48dp capsule with an [icon] and [label], for a row of them on the page (group detail's
 * People / Settle up / Balances): iOS's gray bordered button, a [contentFill] capsule (it's in the page, so no glass)
 * that lights and swells under a finger. [description] replaces the label for TalkBack when the label alone doesn't
 * name the object.
 */
@Composable
internal fun GlassCapsule(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val press = rememberLiquidPress()
    Row(
        modifier
            .heightIn(min = 48.dp)
            .liquidPress(press, CircleShape)
            .background(contentFill())
            .clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(start = 14.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * Top app bar floating over its screen's content, with iOS 26's scroll edge effect ([scrollEdgeEffect]) in place of a
 * bar of its own. The screen's scroll container is the [hazeState] source and applies the Scaffold padding inside its
 * scroll, so the first item starts below the bar. Pass the scroll state's `canScrollBackward` as [scrolled].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassTopAppBar(
    title: @Composable () -> Unit,
    hazeState: HazeState,
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = title,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
        modifier = modifier.scrollEdgeEffect(hazeState, scrolled),
    )
}

/**
 * [GlassTopAppBar] with iOS's large title: the [title] shows large under the bar, and scrolling slides it up under the
 * bar, which then shows it inline, centred. [collapse] is an exitUntilCollapsed behaviour whose connection is on the
 * content. Both titles are headings; the one out of sight is transparent, so TalkBack reads the one shown.
 */
@ExperimentalMaterial3Api
@Composable
internal fun GlassLargeTopAppBar(
    title: @Composable () -> Unit,
    hazeState: HazeState,
    scrolled: Boolean,
    collapse: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val state = collapse.state
    Column(modifier.scrollEdgeEffect(hazeState, scrolled)) {
        CenterAlignedTopAppBar(
            // Comes in as the large title finishes sliding under the bar.
            title = { Box(Modifier.graphicsLayer { alpha = ((state.collapsedFraction - 0.6f) / 0.4f).coerceIn(0f, 1f) }) { title() } },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    // The behaviour collapses it by its own height; it slides up as it goes.
                    val placeable = measurable.measure(constraints)
                    val limit = -placeable.height.toFloat()
                    if (state.heightOffsetLimit != limit) state.heightOffsetLimit = limit
                    val shown = (placeable.height + state.heightOffset).roundToInt().coerceAtLeast(0)
                    layout(placeable.width, shown) { placeable.place(0, shown - placeable.height) }
                }
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        ) {
            ProvideTextStyle(MaterialTheme.typography.headlineLarge, title)
        }
    }
}

/**
 * iOS 26's scroll edge effect for a top bar: no bar of its own. At rest ([scrolled] false) it is flat on the page;
 * once content scrolls beneath, what passes under blurs and fades into the page colour, fully under the bar's controls
 * and softening to nothing over its last 16dp, so there's no hard edge or hairline. One masked blur, no more than the
 * frosted bar it replaces.
 *
 * Tint 0.88 under the controls, above the pill's ~0.8: the bar can carry secondary text (onSurfaceVariant), which
 * must keep 4.5:1 over the worst content beneath (ink panel in light theme: 4.56; white in dark theme: 5.07).
 */
@Composable
private fun Modifier.scrollEdgeEffect(hazeState: HazeState, scrolled: Boolean): Modifier {
    val glass by animateFloatAsState(if (scrolled) 1f else 0f, label = "topBarGlass")
    var height by remember { mutableIntStateOf(0) }
    val fade = with(LocalDensity.current) { 16.dp.toPx() }
    val sized = onSizeChanged { height = it.height }
    if (glass <= 0f) return sized
    val mask = remember(height, fade) {
        Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = height - fade, endY = height.toFloat())
    }
    return sized.hazeEffect(state = hazeState, style = glassStyle(tintAlpha = 0.88f)) {
        alpha = glass
        this.mask = mask
    }
}
