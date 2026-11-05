package com.example.splitwise.ui.main

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop

actual typealias GlassBackdrop = Backdrop

actual typealias GlassLayer = LayerBackdrop

@Composable
actual fun rememberGlassBackdrop(): LayerBackdrop {
    val ground = MaterialTheme.colorScheme.background
    return rememberLayerBackdrop {
        drawRect(ground)
        drawContent()
    }
}

actual fun Modifier.layerBackdrop(backdrop: LayerBackdrop): Modifier = kyantLayerBackdrop(backdrop)

actual fun emptyGlassBackdrop(): Backdrop = emptyBackdrop()

actual val glassBlurs: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

// The lens needs Android 13, blur and vibrancy 12; the library skips what the device can't do.
actual fun Modifier.drawGlass(
    backdrop: Backdrop,
    shape: Shape,
    tint: Color?,
    surface: Color,
    layer: (GraphicsLayerScope.() -> Unit)?,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(4.dp.toPx())
        lens(16.dp.toPx(), 32.dp.toPx())
    },
    // The swell goes through the library's layer block, so it also un-scales what the lens samples.
    layerBlock = layer,
    onDrawSurface = {
        // Hue keeps the backdrop's light and shade but takes the tint's colour, so tinted glass still looks like glass.
        if (tint != null) drawRect(tint, blendMode = BlendMode.Hue)
        drawRect(surface)
    },
)
