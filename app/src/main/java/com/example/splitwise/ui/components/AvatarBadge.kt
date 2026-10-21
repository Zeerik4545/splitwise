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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun AvatarBadge(
    initials: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Box(
        // Decorative: every avatar sits next to the person's name, so TalkBack skips the initials.
        modifier = modifier
            .clearAndSetSemantics {}
            .size(size)
            .clip(CircleShape)
            .background(Color(colorHex)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            // Sized to the fixed circle, so it must not grow with the system font scale.
            fontSize = with(LocalDensity.current) { (size * 0.4f).toSp() },
            lineHeight = with(LocalDensity.current) { (size * 0.5f).toSp() }
        )
    }
}
