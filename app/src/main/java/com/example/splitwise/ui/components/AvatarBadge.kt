package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Guests are stored with this grey; they get the neutral tone. */
private const val GUEST_COLOR = 0xFF757575

/**
 * A person's initials on a circle. The stored [colorHex] only picks one of the theme's tonal containers,
 * so avatars stay in the Metro palette (and never look like a group's line colour) in light and dark.
 */
@Composable
fun AvatarBadge(
    initials: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val scheme = MaterialTheme.colorScheme
    val tones = listOf(
        scheme.primaryContainer to scheme.onPrimaryContainer,
        scheme.secondaryContainer to scheme.onSecondaryContainer,
        scheme.tertiaryContainer to scheme.onTertiaryContainer,
    )
    val (fill, onFill) = if (colorHex == GUEST_COLOR) {
        scheme.surfaceContainerHighest to scheme.onSurfaceVariant
    } else {
        tones[Math.floorMod(colorHex.hashCode(), tones.size)]
    }
    Box(
        // Decorative: every avatar sits next to the person's name, so TalkBack skips the initials.
        modifier = modifier
            .clearAndSetSemantics {}
            .size(size)
            .background(fill, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = onFill,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleMedium,
            // Sized to the fixed circle, so it must not grow with the system font scale.
            fontSize = with(LocalDensity.current) { (size * 0.4f).toSp() },
            lineHeight = with(LocalDensity.current) { (size * 0.5f).toSp() }
        )
    }
}
