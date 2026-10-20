package com.example.splitwise.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.splitwise.data.SyncState

// M2 scaffold: placeholder bodies with the final signatures. The state-views agent implements them.

/** Full-area progress with stable layout; never a fake empty state. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** Explains why a list is empty and offers one relevant action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Text(title, modifier)
}

/** A load failed; keeps the user in place and offers retry. */
@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Text(message, modifier)
}

/** The user lost access to this content (e.g. removed from a group). */
@Composable
fun PermissionLostState(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Text("No access", modifier)
}

/** Non-blocking banner shown above usable content while it comes from the local cache. */
@Composable
fun OfflineBanner(lastSyncedAt: Long?, modifier: Modifier = Modifier) {
    Text("Offline", modifier)
}

/**
 * Picks the right state for a data-driven screen:
 * Loading → [LoadingState]; Failed → [ErrorState] / [PermissionLostState]; Synced + [isEmpty] → [empty];
 * Synced → [content] (with [OfflineBanner] above it when served from cache).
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
        is SyncState.Failed -> ErrorState(syncState.message, onRetry, modifier)
        is SyncState.Synced -> if (isEmpty) empty() else content()
    }
}
