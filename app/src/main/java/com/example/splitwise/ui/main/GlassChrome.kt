package com.example.splitwise.ui.main

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** Pill height plus its bottom margin: the space below a screen's last item so it can scroll clear of the pill. */
internal val GlassBarReserve: Dp = 64.dp + 12.dp + 16.dp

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
 * Floating icon-only tab bar on frosted glass. The selected tab sits in an orange capsule that slides
 * between tabs. Each tab keeps its name in semantics (TalkBack, tests) and is a 48dp+ target.
 */
@Composable
internal fun GlassTabBar(
    hazeState: HazeState,
    selected: TopLevelTab,
    onSelect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = TopLevelTab.entries
    Box(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .height(64.dp)
            .shadow(16.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(CircleShape)
            .hazeEffect(state = hazeState, style = glassStyle(tintAlpha = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) null else 0.86f))
            .border(1.dp, glassRim(), CircleShape),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight().padding(6.dp)) {
            val slot = maxWidth / tabs.size
            val indicatorX by animateDpAsState(slot * tabs.indexOf(selected), label = "tabIndicator")
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(slot)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            )
            Row(Modifier.fillMaxWidth().fillMaxHeight().selectableGroup()) {
                tabs.forEach { tab ->
                    val isSelected = tab == selected
                    val label = stringResource(tab.label)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                            // Icon-only: the name stays in semantics, so TalkBack (and tests) still read "Activity" etc.
                            .semantics { text = AnnotatedString(label) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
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
