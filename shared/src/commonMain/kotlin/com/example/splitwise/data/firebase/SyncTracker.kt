package com.example.splitwise.data.firebase

import com.example.splitwise.data.SyncState
import kotlin.time.Clock

/**
 * Folds the ledger listeners' snapshot metadata into one [SyncState]. No Firebase types, so it is
 * unit-testable; [LedgerListeners] feeds it from main-thread snapshot callbacks.
 *
 * Listeners are identified by key and can be added or removed while signed in (one per group the
 * user belongs to). [SyncState.Loading] lasts until every listener active at that point has reported
 * once; a listener added later counts as "not confirmed by the server" (`fromCache`) until it reports,
 * so a new group never flips the whole app back to Loading.
 */
class SyncTracker(private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    // Latest isFromCache per active listener; null until that listener's first snapshot.
    private val fromCache = mutableMapOf<String, Boolean?>()
    private var lastSyncedAt: Long? = null

    var state: SyncState = SyncState.Loading
        private set

    /** Listeners (re)attached within the same session: Loading again, but [lastSyncedAt] is kept. */
    fun restart(): SyncState {
        fromCache.clear()
        state = SyncState.Loading
        return state
    }

    /** M8: a new session starts from the persisted last sync time, so cached data is labelled with it. */
    fun restore(lastSyncedAt: Long?) {
        if (this.lastSyncedAt == null) this.lastSyncedAt = lastSyncedAt
    }

    /** New session (sign-out / user switch): forget everything, including [lastSyncedAt]. */
    fun reset(): SyncState {
        lastSyncedAt = null
        return restart()
    }

    fun add(listener: String): SyncState {
        if (listener !in fromCache) fromCache[listener] = null
        return recompute()
    }

    fun remove(listener: String): SyncState {
        fromCache.remove(listener)
        return recompute()
    }

    fun onSnapshot(listener: String, isFromCache: Boolean): SyncState {
        // A late callback from a removed listener doesn't count.
        if (listener !in fromCache) return state
        fromCache[listener] = isFromCache
        return recompute()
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

    private fun recompute(): SyncState {
        // Listeners are stopped after a failure; only restart()/reset() clear it.
        if (state is SyncState.Failed) return state
        if (fromCache.values.any { it == null }) {
            if (state is SyncState.Synced) state = SyncState.Synced(fromCache = true, lastSyncedAt = lastSyncedAt)
            return state
        }
        val cached = fromCache.values.any { it == true }
        if (!cached) lastSyncedAt = clock()
        state = SyncState.Synced(fromCache = cached, lastSyncedAt = lastSyncedAt)
        return state
    }
}
