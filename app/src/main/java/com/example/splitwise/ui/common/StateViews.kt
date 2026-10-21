package com.example.splitwise.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.painterResource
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.format.Formatters

/** Full-area progress with stable layout; never a fake empty state. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.common_state_loading)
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
    /** An `R.drawable.illus_*` illustration (decorative; light and night variants ship). */
    @DrawableRes illustration: Int? = null,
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
        actionLabel = stringResource(R.string.common_state_retry),
        onAction = onRetry,
        announce = true,
    )
}

/** The user lost access to this content (e.g. removed from a group). */
@Composable
fun PermissionLostState(onBack: () -> Unit, modifier: Modifier = Modifier) {
    StateMessage(
        title = stringResource(R.string.common_state_permission_lost_title),
        body = stringResource(R.string.common_state_permission_lost_body),
        modifier = modifier,
        actionLabel = stringResource(R.string.common_state_go_back),
        onAction = onBack,
    )
}

/** Non-blocking banner shown above usable content while it comes from the local cache. */
@Composable
fun OfflineBanner(lastSyncedAt: Long?, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Column {
                Text(stringResource(R.string.common_state_offline), style = MaterialTheme.typography.bodyMedium)
                // ---- M8 ---- lastSyncedAt is persisted per user, so it survives restarts.
                Text(
                    if (lastSyncedAt != null) stringResource(R.string.common_state_last_synced, Formatters.dateTime(lastSyncedAt))
                    else stringResource(R.string.m8_waiting_first_sync),
                    style = MaterialTheme.typography.bodySmall,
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
    @DrawableRes illustration: Int? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (illustration != null) {
            Image(
                painter = painterResource(illustration),
                contentDescription = null, // decorative: the title and body carry the message
                modifier = Modifier.widthIn(max = 220.dp).fillMaxWidth().aspectRatio(1f).padding(bottom = 8.dp),
            )
        }
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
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
            Button(onClick = onAction, modifier = Modifier.padding(top = 8.dp)) { Text(actionLabel) }
        }
    }
}
