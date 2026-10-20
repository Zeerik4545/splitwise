package com.example.splitwise.data.firebase

import com.example.splitwise.data.SyncState

/**
 * Folds the ledger listeners' snapshot metadata into one [SyncState]. No Firebase types, so it is
 * unit-testable; [LedgerListeners] feeds it from main-thread snapshot callbacks.
 */
internal class SyncTracker(
    listenerCount: Int,
    private val clock: () -> Long = System::currentTimeMillis
) {
    // Latest isFromCache per listener; null until that listener's first snapshot.
    private val fromCache = arrayOfNulls<Boolean>(listenerCount)
    private var lastSyncedAt: Long? = null

    var state: SyncState = SyncState.Loading
        private set

    /** Listeners (re)attached within the same session: Loading again, but [lastSyncedAt] is kept. */
    fun restart(): SyncState {
        fromCache.fill(null)
        state = SyncState.Loading
        return state
    }

    /** New session (sign-out / user switch): forget everything, including [lastSyncedAt]. */
    fun reset(): SyncState {
        lastSyncedAt = null
        return restart()
    }

    fun onSnapshot(listener: Int, isFromCache: Boolean): SyncState {
        // Listeners are stopped after a failure; only restart()/reset() clear it.
        if (state is SyncState.Failed) return state
        fromCache[listener] = isFromCache
        if (fromCache.any { it == null }) return state
        val cached = fromCache.any { it == true }
        if (!cached) lastSyncedAt = clock()
        state = SyncState.Synced(fromCache = cached, lastSyncedAt = lastSyncedAt)
        return state
    }

    fun onError(permissionDenied: Boolean, offline: Boolean): SyncState {
        val message = when {
            permissionDenied -> "You no longer have access to some of this data."
            offline -> "Can't reach the server. Check your connection and try again."
            else -> "Couldn't load your latest data. Please try again."
        }
        state = SyncState.Failed(message, permissionDenied)
        return state
    }
}
