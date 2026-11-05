package com.example.splitwise.ui.auth

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.app_name
import com.example.splitwise.resources.auth_skyline
import com.example.splitwise.resources.auth_tagline
import com.example.splitwise.resources.brand_mark
import com.example.splitwise.theme.Ink
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import com.example.splitwise.ui.main.glassStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/** Muted text on the ink ground (8.5:1 on [Ink]). */
private val OnInkMuted = Color(0xFFA9B4C0)

/** Skyline fill: [InkSoft] was too faint to read on ink; still well under the lines. */
private val SkylineTint = Color(0xFF222D39)

private const val DRAW_MS = 900
private const val STAGGER_MS = 90

/** The lines draw in once per process: not again on rotation or when coming back from Create account. */
private var backdropPlayed = false

/** One metro line in fractions of the screen (x of width, y of height), with stations as fractions of its length. */
private class MapLine(val color: Color, val points: List<Offset>, val stations: List<Float>)

private val Interchange = Offset(0.74f, 0.26f)

// The four lines meet at one interchange, right of the lockup (orange starts right of the tagline's end); three run on down behind the glass card,
// so the card always has colour to blur.
private val MapLines = listOf(
    MapLine(Color(0xFFC8480F), listOf(Offset(0.60f, -0.03f), Interchange, Offset(0.84f, 0.47f), Offset(1.05f, 0.47f)), listOf(0.16f)),
    MapLine(Color(0xFF1F5FBF), listOf(Offset(-0.05f, 0.36f), Offset(0.38f, 0.36f), Offset(0.48f, 0.26f), Interchange, Offset(1.05f, 0.26f)), listOf(0.22f)),
    MapLine(Color(0xFFC2185B), listOf(Offset(1.05f, 0.11f), Interchange, Offset(0.46f, 0.39f), Offset(0.46f, 1.05f)), listOf(0.08f, 0.30f)),
    MapLine(Color(0xFF00843D), listOf(Offset(0.74f, -0.03f), Interchange, Offset(0.74f, 0.50f), Offset(0.88f, 0.62f), Offset(0.88f, 1.05f)), listOf(0.10f, 0.42f)),
)

/** True the first time a backdrop shows in this process; the caller animates its entrance then. */
@Composable
internal fun rememberFirstBackdrop(): Boolean = remember { !backdropPlayed.also { backdropPlayed = true } }

/** Decorative metro map on the ink ground: four lines that draw in, then the interchange springs in. */
@Composable
internal fun LineMap(animate: Boolean, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val ring = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(DRAW_MS + STAGGER_MS * (MapLines.size - 1), easing = LinearEasing))
        ring.animateTo(1f, spring(dampingRatio = 0.6f))
    }
    // Mirrored in RTL, so the map stays on the side away from the (mirrored) lockup.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.graphicsLayer { if (rtl) scaleX = -1f }) {
        val elapsed = progress.value * (DRAW_MS + STAGGER_MS * (MapLines.size - 1))
        val line = Stroke(12.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.cornerPathEffect(28.dp.toPx()))
        val stationRadius = 7.dp.toPx()
        val stationRing = Stroke(3.dp.toPx())
        MapLines.forEachIndexed { i, mapLine ->
            val t = FastOutSlowInEasing.transform(((elapsed - i * STAGGER_MS) / DRAW_MS).coerceIn(0f, 1f))
            if (t == 0f) return@forEachIndexed
            val path = Path().apply {
                mapLine.points.forEachIndexed { j, p ->
                    if (j == 0) moveTo(p.x * size.width, p.y * size.height) else lineTo(p.x * size.width, p.y * size.height)
                }
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val drawn = Path().also { measure.getSegment(0f, measure.length * t, it, true) }
            drawPath(drawn, mapLine.color, style = line)
            mapLine.stations.filter { it <= t }.forEach { f ->
                val at = measure.getPosition(measure.length * f)
                drawCircle(Ink, stationRadius, at)
                drawCircle(Color.White, stationRadius, at, style = stationRing)
            }
        }
        if (ring.value > 0f) {
            val at = Offset(Interchange.x * size.width, Interchange.y * size.height)
            val r = 16.dp.toPx() * ring.value
            drawCircle(Ink, r, at)
            drawCircle(Color.White, r, at, style = Stroke(6.dp.toPx()))
        }
    }
}

/** City silhouette, one step above [Ink], on the ink ground, its base at the bottom of [modifier]'s box; decorative. */
@Composable
internal fun Skyline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Image(
            painterResource(Res.drawable.auth_skyline),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            colorFilter = ColorFilter.tint(SkylineTint),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Mark, app name and (on the hero) the tagline, in white on the ink ground. The name is `app_name`, so it renames itself. */
@Composable
internal fun Lockup(hero: Boolean, modifier: Modifier = Modifier) {
    val name = stringResource(Res.string.app_name)
    if (hero) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Image(painterResource(Res.drawable.brand_mark), contentDescription = null, modifier = Modifier.size(44.dp))
            Text(name, style = MaterialTheme.typography.displaySmall, color = Color.White)
            Text(stringResource(Res.string.auth_tagline), style = MaterialTheme.typography.bodyLarge, color = OnInkMuted)
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(Res.drawable.brand_mark), contentDescription = null, modifier = Modifier.size(32.dp))
            Text(name, style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
    }
}

/**
 * The one glass surface on the auth screens: a frosted card over the line map ([hazeState] is the map's source).
 * Tint keeps every text colour on it at >= 4.5:1 over the worst backdrop (bare ink): light 0.97 (primary 4.50:1),
 * dark 0.78 (onSurfaceVariant 5.92:1). Below Android 12 Haze draws the tint solid.
 */
@Composable
internal fun GlassCard(hazeState: HazeState, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shape = MaterialTheme.shapes.extraLarge
    val rim = Brush.verticalGradient(
        if (dark) listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.03f))
        else listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.06f)),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .hazeEffect(state = hazeState, style = glassStyle(tintAlpha = if (dark) null else 0.97f))
            .border(1.dp, rim, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/** Fade-and-rise entrance for the lockup and card; the form takes input from the first frame. */
@Composable
internal fun Modifier.entrance(animate: Boolean, rise: Int): Modifier {
    val appear = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        alpha = appear.value
        translationY = (1f - appear.value) * rise.dp.toPx()
    }
}

/** Light status- and navigation-bar icons while the ink ground shows, in both themes; restored on leave. */
@Composable
internal fun LightSystemBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val nav = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = nav
        }
    }
}
