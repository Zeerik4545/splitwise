package com.example.splitwise.ui.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

actual interface GlassBackdrop

actual class GlassLayer internal constructor(internal val haze: HazeState, internal val ground: Color) : GlassBackdrop

private object NoBackdrop : GlassBackdrop

@Composable
actual fun rememberGlassBackdrop(): GlassLayer {
    val ground = MaterialTheme.colorScheme.background
    val haze = remember { HazeState() }
    return remember(haze, ground) { GlassLayer(haze, ground) }
}

actual fun Modifier.layerBackdrop(backdrop: GlassLayer): Modifier = hazeSource(backdrop.haze)

actual fun emptyGlassBackdrop(): GlassBackdrop = NoBackdrop

actual val glassBlurs: Boolean get() = true

// ponytail: haze's blur stands in for Android's lens + blur + vibrancy (user decision); the surface, tint and rim match.
actual fun Modifier.drawGlass(
    backdrop: GlassBackdrop,
    shape: Shape,
    tint: Color?,
    surface: Color,
    layer: (GraphicsLayerScope.() -> Unit)?,
): Modifier {
    val clipped = graphicsLayer {
        layer?.invoke(this)
        this.shape = shape
        clip = true
    }
    val blurred = (backdrop as? GlassLayer)?.let {
        clipped.hazeEffect(it.haze, HazeStyle(backgroundColor = it.ground, tint = null, blurRadius = 8.dp, noiseFactor = 0f))
    } ?: clipped
    return blurred.drawBehind {
        if (tint != null) drawRect(tint, blendMode = BlendMode.Hue)
        drawRect(surface)
    }
}
