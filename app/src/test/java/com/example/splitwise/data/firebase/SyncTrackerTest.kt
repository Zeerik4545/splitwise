package com.example.splitwise.data.firebase

import com.example.splitwise.data.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTrackerTest {

    private var now = 1_000L
    private val tracker = SyncTracker(listenerCount = 4, clock = { now })

    private fun reportAll(fromCache: Boolean): SyncState {
        var state: SyncState = SyncState.Loading
        repeat(4) { state = tracker.onSnapshot(it, fromCache) }
        return state
    }

    @Test
    fun staysLoadingUntilAllListenersReport() {
        assertEquals(SyncState.Loading, tracker.state)
        assertEquals(SyncState.Loading, tracker.onSnapshot(0, isFromCache = false))
        assertEquals(SyncState.Loading, tracker.onSnapshot(1, isFromCache = false))
        // A repeat from the same listener doesn't count as another listener.
        assertEquals(SyncState.Loading, tracker.onSnapshot(1, isFromCache = false))
        assertEquals(SyncState.Loading, tracker.onSnapshot(2, isFromCache = false))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L), tracker.onSnapshot(3, isFromCache = false))
    }

    @Test
    fun cacheThenServer_setsLastSyncedOnlyWhenAllConfirmed() {
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), reportAll(fromCache = true))

        now = 2_000L
        // Three of four confirmed by the server: still from cache, no sync time yet.
        repeat(3) { tracker.onSnapshot(it, isFromCache = false) }
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), tracker.state)

        now = 3_000L
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 3_000L), tracker.onSnapshot(3, isFromCache = false))

        // Going offline again keeps the last confirmed time.
        now = 4_000L
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 3_000L), tracker.onSnapshot(2, isFromCache = true))
    }

    @Test
    fun errors_mapToFailed() {
        val denied = tracker.onError(permissionDenied = true, offline = false)
        assertTrue(denied is SyncState.Failed)
        denied as SyncState.Failed
        assertTrue(denied.permissionDenied)
        assertEquals("You no longer have access to some of this data.", denied.message)

        val offline = tracker.onError(permissionDenied = false, offline = true) as SyncState.Failed
        assertFalse(offline.permissionDenied)

        val other = tracker.onError(permissionDenied = false, offline = false) as SyncState.Failed
        assertFalse(other.permissionDenied)
        assertTrue(offline.message != other.message)
    }

    @Test
    fun failedIgnoresLateSnapshotsUntilRestart() {
        reportAll(fromCache = false)
        val failed = tracker.onError(permissionDenied = false, offline = false)
        assertEquals(failed, tracker.onSnapshot(0, isFromCache = false))
        assertEquals(failed, tracker.state)
    }

    @Test
    fun restart_returnsToLoadingAndKeepsLastSyncedAt() {
        reportAll(fromCache = false)
        tracker.onError(permissionDenied = false, offline = true)

        assertEquals(SyncState.Loading, tracker.restart())
        now = 5_000L
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 1_000L), reportAll(fromCache = true))
    }

    @Test
    fun reset_forNewSessionForgetsLastSyncedAt() {
        reportAll(fromCache = false)

        assertEquals(SyncState.Loading, tracker.reset())
        assertEquals(SyncState.Loading, tracker.onSnapshot(0, isFromCache = true))
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), reportAll(fromCache = true))
    }
}
