package com.example.splitwise.ui.common

import org.jetbrains.compose.resources.DrawableResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.common_state_go_back
import com.example.splitwise.resources.common_state_last_synced
import com.example.splitwise.resources.common_state_loading
import com.example.splitwise.resources.common_state_offline
import com.example.splitwise.resources.common_state_permission_lost_body
import com.example.splitwise.resources.common_state_permission_lost_title
import com.example.splitwise.resources.common_state_retry
import com.example.splitwise.resources.m8_waiting_first_sync
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.LocalBottomGlassPadding

/** Full-area progress with stable layout; never a fake empty state. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val label = stringResource(Res.string.common_state_loading)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = label })
    }
}

/** Explains why a list is empty and offers one relevant action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** An `Res.drawable.illus_*` illustration (decorative; light and night variants ship). */
    illustration: DrawableResource? = null,
) {
    StateMessage(title = title, body = body, modifier = modifier, actionLabel = actionLabel, onAction = onAction, illustration = illustration)
}

/** A load failed; keeps the user in place and offers retry. */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    StateMessage(
        title = null,
        body = message,
        modifier = modifier,
        actionLabel = stringResource(Res.string.common_state_retry),
        onAction = onRetry,
        announce = true,
        icon = Icons.Outlined.ErrorOutline,
    )
}

/** The user lost access to this content (e.g. removed from a group). */
@Composable
fun PermissionLostState(onBack: () -> Unit, modifier: Modifier = Modifier) {
    StateMessage(
        title = stringResource(Res.string.common_state_permission_lost_title),
        body = stringResource(Res.string.common_state_permission_lost_body),
        modifier = modifier,
        actionLabel = stringResource(Res.string.common_state_go_back),
        onAction = onBack,
        icon = Icons.Outlined.Lock,
    )
}

/** Non-blocking banner shown above usable content while it comes from the local cache. */
@Composable
fun OfflineBanner(lastSyncedAt: Long?, modifier: Modifier = Modifier) {
    Surface(
        // Calm signage strip: neutral surface, no alarm colour.
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column {
                Text(stringResource(Res.string.common_state_offline), style = MaterialTheme.typography.bodyMedium)
                // ---- M8 ---- lastSyncedAt is persisted per user, so it survives restarts.
                Text(
                    if (lastSyncedAt != null) stringResource(Res.string.common_state_last_synced, Formatters.dateTime(lastSyncedAt))
                    else stringResource(Res.string.m8_waiting_first_sync),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Picks the right state for a data-driven screen:
 * Loading → [LoadingState]; Failed → [ErrorState] / [PermissionLostState]; Synced + [isEmpty] → [empty];
 * Synced → [content] (with [OfflineBanner] above it when served from cache).
 *
 * Needs a bounded height (e.g. Scaffold content): [content] gets the space left under the banner,
 * so lazy lists inside it still scroll.
 */
@Composable
fun SyncStateContainer(
    syncState: SyncState,
    isEmpty: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onPermissionLost: () -> Unit = {},
    empty: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    when (syncState) {
        SyncState.Loading -> LoadingState(modifier)
        is SyncState.Failed ->
            if (syncState.permissionDenied) PermissionLostState(onPermissionLost, modifier)
            else ErrorState(syncState.message, onRetry, modifier)
        is SyncState.Synced -> Column(modifier) {
            // Offline-but-empty still gets the banner so the user knows the empty list may be stale.
            if (syncState.fromCache) OfflineBanner(syncState.lastSyncedAt)
            Box(Modifier.weight(1f).fillMaxWidth()) { if (isEmpty) empty() else content() }
        }
    }
}

/** Centered title/body/action block shared by the empty, error and permission states. Scrolls at large font sizes. */
@Composable
private fun StateMessage(
    title: String?,
    body: String,
    modifier: Modifier,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    announce: Boolean = false,
    illustration: DrawableResource? = null,
    icon: ImageVector? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalBottomGlassPadding.current) // keeps the action clear of the floating tab pill
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (illustration != null) {
            Image(
                painter = painterResource(illustration),
                contentDescription = null, // decorative: the title and body carry the message
                modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth().aspectRatio(1f).padding(bottom = 8.dp),
            )
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(top = 4.dp)) { Text(actionLabel) }
        }
    }
}
