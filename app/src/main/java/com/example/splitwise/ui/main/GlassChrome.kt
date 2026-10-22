package com.example.splitwise.ui.main

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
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
 */
@Composable
internal fun GlassTabBar(
    backdrop: Backdrop,
    selected: TopLevelTab,
    onSelect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = TopLevelTab.entries
    val labels = tabs.map { stringResource(it.label) }
    LiquidSelectionBar(
        backdrop = backdrop,
        count = tabs.size,
        selected = tabs.indexOf(selected),
        onSelect = { onSelect(tabs[it]) },
        inset = 6.dp,
        grow = 20.dp,
        swell = 16.dp,
        modifier = modifier.padding(horizontal = 24.dp).fillMaxWidth().height(64.dp),
        // Icon-only: the name stays in semantics, so TalkBack (and tests) still read "Activity" etc.
        itemModifier = { Modifier.fillMaxHeight().semantics { text = AnnotatedString(labels[it]) } },
    ) { index, ink ->
        Icon(tabs[index].icon, contentDescription = null, tint = ink)
    }
}

/**
 * Two or more text segments on one glass track. The selection flows like the tab bar's but stays inside the track:
 * a segmented control is a closed track, so the pill never puffs past its slot and its stretch is clipped to the track.
 */
@Composable
internal fun GlassSegmentedRow(
    backdrop: Backdrop,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidSelectionBar(
        backdrop = backdrop,
        count = options.size,
        selected = selected,
        onSelect = onSelect,
        inset = 4.dp,
        grow = 0.dp,
        swell = 4.dp,
        contained = true,
        modifier = modifier.fillMaxWidth(),
        itemModifier = { Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp) },
    ) { index, ink ->
        Text(options[index], style = MaterialTheme.typography.labelLarge, color = ink)
    }
}

/**
 * [count] equal slots on a glass capsule with an orange selection that flows between them, as iOS 26's tab bar: see
 * [LiquidSelection]. A tap selects at once (the motion is only visual); the capsule also drags, settling on release.
 * The capsule [grow]s that much under a press and the bar [swell]s that much; [inset] is the gutter round the slots.
 * [contained] keeps the capsule (stretch, wobble, shadow) clipped inside the track and the items' press growth small.
 * Layers, bottom to top: the glass (with the light riding on the capsule), the capsule, the items in [ink].
 */
@Composable
private fun LiquidSelectionBar(
    backdrop: Backdrop,
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    inset: Dp,
    grow: Dp,
    swell: Dp,
    modifier: Modifier,
    itemModifier: (index: Int) -> Modifier,
    contained: Boolean = false,
    item: @Composable (index: Int, ink: Color) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val selection = remember(count) { LiquidSelection(selected, count, scope) }
    // Back, a test, any change not made here: it flows without the press. Unchanged (first composition), it stays put.
    LaunchedEffect(selection, selected) { selection.select(selected, pressed = false) }
    val settled by rememberUpdatedState<(Int) -> Unit> { if (it != selected) onSelect(it) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .liquidGlass(backdrop, CircleShape, layer = { swellBar(selection, swell) })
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
                .graphicsLayer { swellBar(selection, swell) }
                .pointerInput(selection, rtl) { dragCapsule(selection, inset.toPx(), rtl) { settled(it) } }
                .padding(inset),
        ) {
            LiquidCapsule(backdrop, selection, grow, Modifier.matchParentSize().then(if (contained) Modifier.clip(CircleShape) else Modifier))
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
                                    selection.select(index, pressed = true)
                                    onSelect(index)
                                },
                            )
                            .then(itemModifier(index)),
                        contentAlignment = Alignment.Center,
                    ) {
                        // The items grow up to 20% under the press, like Kyant's tabs (8% in a contained track).
                        val itemGrow = if (contained) 0.08f else 0.2f
                        Box(Modifier.graphicsLayer { val s = 1f + itemGrow * selection.pressure.value; scaleX = s; scaleY = s }) {
                            item(index, if (isSelected) scheme.onPrimaryContainer else scheme.onSurface)
                        }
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

/**
 * The orange capsule: placed at the selection's slot (layout phase), puffed out and stretched (layer), and while pressed
 * turned to orange glass like [GlassFab]'s, at most a quarter clear so its ink keeps >= 3:1, bending what's beneath at
 * its rim (Android 13+), with a highlight, a shadow and an inner shadow (draw). At rest it's the solid capsule it was.
 * Below Android 12 it stays solid; the motion is the same.
 */
@Composable
private fun LiquidCapsule(backdrop: Backdrop, selection: LiquidSelection, grow: Dp, modifier: Modifier) {
    val fill = MaterialTheme.colorScheme.primaryContainer
    val glassy = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(
        modifier
            .layout { measurable, constraints ->
                val slot = constraints.maxWidth.toFloat() / selection.count
                val capsule = measurable.measure(Constraints.fixed(slot.roundToInt(), constraints.maxHeight))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    capsule.placeRelative((selection.position.value * slot).roundToInt(), 0)
                }
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { CircleShape },
                effects = {
                    val p = selection.pressure.value.coerceIn(0f, 1f)
                    if (glassy && p > 0f) {
                        vibrancy()
                        blur(4.dp.toPx())
                        lens(10.dp.toPx() * p, 14.dp.toPx() * p, chromaticAberration = true)
                    }
                },
                // None at rest, so the idle capsule draws no shadow or highlight passes.
                highlight = { selection.pressure.value.takeIf { it > 0f }?.let { Highlight.Default.copy(alpha = it.coerceAtMost(1f)) } },
                shadow = { selection.pressure.value.takeIf { it > 0f }?.let { Shadow(alpha = it.coerceAtMost(1f)) } },
                innerShadow = {
                    selection.pressure.value.takeIf { it > 0f }?.let { InnerShadow(radius = 8.dp * it.coerceAtMost(1f), alpha = it.coerceAtMost(1f)) }
                },
                layerBlock = {
                    val speed = selection.speed
                    scaleX = capsuleScale(selection.growX.value, grow.toPx(), size.width, dropletLength(speed))
                    scaleY = capsuleScale(selection.growY.value, grow.toPx(), size.height, dropletThickness(speed))
                },
                onDrawSurface = {
                    val p = selection.pressure.value.coerceIn(0f, 1f)
                    if (glassy && p > 0f) drawRect(fill, blendMode = BlendMode.Hue)
                    drawRect(fill.copy(alpha = if (glassy) 1f - 0.25f * p else 1f))
                },
            ),
    )
}

/**
 * A finger landing on the capsule presses it; dragged, the capsule follows (as in Kyant's catalog) and on release
 * settles in the nearest slot, which [onSettle] gets. A touch elsewhere is the tabs' own. Taps aren't consumed, so
 * the tab under the finger still gets its click; a drag is, which cancels that click.
 */
private suspend fun PointerInputScope.dragCapsule(selection: LiquidSelection, inset: Float, rtl: Boolean, onSettle: (Int) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat()
        if (slotAt(down.position.x, width, inset, selection.count, rtl) != selection.target) return@awaitEachGesture
        val slot = (width - 2 * inset) / selection.count
        val along = if (rtl) -1f else 1f
        selection.touch()
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            selection.drag(over * along / slot, over)
        }
        if (start == null) return@awaitEachGesture selection.lift()
        horizontalDrag(start.id) { change ->
            val dx = change.positionChange().x
            change.consume()
            selection.drag(dx * along / slot, dx)
        }
        onSettle(selection.settle())
    }
}

/** Search field on a glass capsule. The placeholder is the field's name, so it is the label TalkBack and tests find. */
@Composable
internal fun GlassSearchField(
    backdrop: Backdrop,
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurface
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
                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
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
            // onSurface, not onSurfaceVariant: grey would need a near-opaque surface to keep 4.5:1 over what scrolls by.
            focusedPlaceholderColor = ink.copy(alpha = 0.75f),
            unfocusedPlaceholderColor = ink.copy(alpha = 0.75f),
            focusedLeadingIconColor = ink,
            unfocusedLeadingIconColor = ink,
            focusedTrailingIconColor = ink,
            unfocusedTrailingIconColor = ink,
        ),
        interactionSource = presses,
        modifier = modifier.fillMaxWidth().liquidGlass(backdrop, CircleShape, press = press).indication(presses, press),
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
 */
@Composable
internal fun GlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val press = rememberLiquidPress()
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(40.dp)
                .liquidGlass(emptyBackdrop(), CircleShape, press = press)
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
 * A screen action as a 48dp glass capsule with an [icon] and [label], for a row of them on the page (group detail's
 * People / Settle up / Balances). Like [GlassIconButton] it sits in the content, so it samples no backdrop.
 * [description] replaces the label for TalkBack when the label alone doesn't name the object.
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
            .liquidGlass(emptyBackdrop(), CircleShape, press = press)
            .clip(CircleShape)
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
 * Dropdown for a [GlassIconButton]: a rounded panel with the glass rim and a deep soft shadow. Popups live in their own
 * window, so there's nothing to blur; the panel stays opaque enough for its text. Its items are the callers' own
 * M3 rows, so instead of their grey ripples the panel carries the liquid light: it rises where the finger lands and
 * follows it from item to item (no swell; the panel stays put).
 */
@Composable
internal fun GlassMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val presses = remember { MutableInteractionSource() }
    val press = rememberLiquidPress()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = Modifier.reportPresses(presses).followPointer(press).indication(presses, press),
            shape = RoundedCornerShape(20.dp),
            containerColor = if (scheme.surface.luminance() < 0.5f) scheme.surfaceContainerHigh else scheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, glassRim()),
            content = content,
        )
    }
}

/** Reports every finger on the panel to [presses] as a press, without consuming it, so the items still get their taps. */
private fun Modifier.reportPresses(presses: MutableInteractionSource): Modifier = pointerInput(presses) {
    awaitEachGesture {
        val press = PressInteraction.Press(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position)
        presses.tryEmit(press)
        val up = waitForUpOrCancellation(PointerEventPass.Initial)
        presses.tryEmit(if (up != null) PressInteraction.Release(press) else PressInteraction.Cancel(press))
    }
}

/**
 * Top app bar floating over its screen's content. At rest ([scrolled] false) it is flat on the page; once content
 * scrolls beneath it, it fades to frosted glass with a 1dp hairline. The screen's scroll container is the
 * [hazeState] source and applies the Scaffold padding inside its scroll, so the first item starts below the bar.
 * Pass the scroll state's `canScrollBackward` as [scrolled].
 *
 * Tint 0.88, above the pill's ~0.8: the bar can carry secondary text (onSurfaceVariant), which must keep 4.5:1 over
 * the worst content beneath (ink panel in light theme: 4.56; white in dark theme: 5.07).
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
    val glass by animateFloatAsState(if (scrolled) 1f else 0f, label = "topBarGlass")
    val hairline = MaterialTheme.colorScheme.outlineVariant
    val glassModifier = if (glass > 0f) {
        Modifier
            .hazeEffect(state = hazeState, style = glassStyle(tintAlpha = 0.88f)) { alpha = glass }
            .drawBehind {
                val h = 1.dp.toPx()
                drawRect(hairline.copy(alpha = glass), topLeft = Offset(0f, size.height - h), size = Size(size.width, h))
            }
    } else {
        Modifier
    }
    TopAppBar(
        title = title,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
        modifier = modifier.then(glassModifier),
    )
}
