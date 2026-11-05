package com.example.splitwise.ui.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape

// Liquid Glass's platform half (docs/IOS_PORT.md, Phase 4 step B). Android: Kyant's backdrop library (lens, blur,
// vibrancy); iOS: a haze blur under the same surface and rim, an approximation without the lens.

/** What Liquid Glass samples: Kyant's Backdrop on Android, a haze source on iOS. */
expect interface GlassBackdrop

/** A backdrop recorded from content: put [layerBackdrop] on that content; glass must sit outside it. */
expect class GlassLayer : GlassBackdrop

/** The content Liquid Glass samples, over the page's background colour. */
@Composable
expect fun rememberGlassBackdrop(): GlassLayer

/** Records this content into [backdrop]. */
expect fun Modifier.layerBackdrop(backdrop: GlassLayer): Modifier

/** Glass with nothing to sample (a popup's own window). */
expect fun emptyGlassBackdrop(): GlassBackdrop

/** Whether glass blurs what passes beneath (Android 12+, iOS). Where it can't, the glass surface turns opaque. */
expect val glassBlurs: Boolean

/**
 * The glass: [backdrop] bent at the edges, blurred and saturated, clipped to [shape], under [tint]'s hue and the
 * [surface] colour. [layer] transforms the glass together with what it samples.
 */
expect fun Modifier.drawGlass(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color?,
    surface: Color,
    layer: (GraphicsLayerScope.() -> Unit)?,
): Modifier
