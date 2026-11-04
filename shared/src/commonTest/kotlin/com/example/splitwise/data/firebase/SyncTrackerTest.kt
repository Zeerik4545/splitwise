package com.example.splitwise.data.firebase

import com.example.splitwise.data.SyncState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncTrackerTest {

    private var now = 1_000L
    private val keys = listOf("a", "b", "c", "d")
    private val tracker = SyncTracker(clock = { now }).also { t -> keys.forEach { t.add(it) } }

    private fun addAll() = keys.forEach { tracker.add(it) }

    private fun reportAll(fromCache: Boolean): SyncState {
        var state: SyncState = SyncState.Loading
        keys.forEach { state = tracker.onSnapshot(it, fromCache) }
        return state
    }

    @Test
    fun staysLoadingUntilAllListenersReport() {
        assertEquals(SyncState.Loading, tracker.state)
        assertEquals(SyncState.Loading, tracker.onSnapshot("a", isFromCache = false))
        assertEquals(SyncState.Loading, tracker.onSnapshot("b", isFromCache = false))
        // A repeat from the same listener doesn't count as another listener.
        assertEquals(SyncState.Loading, tracker.onSnapshot("b", isFromCache = false))
        assertEquals(SyncState.Loading, tracker.onSnapshot("c", isFromCache = false))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L), tracker.onSnapshot("d", isFromCache = false))
    }

    @Test
    fun cacheThenServer_setsLastSyncedOnlyWhenAllConfirmed() {
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), reportAll(fromCache = true))

        now = 2_000L
        // Three of four confirmed by the server: still from cache, no sync time yet.
        keys.take(3).forEach { tracker.onSnapshot(it, isFromCache = false) }
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), tracker.state)

        now = 3_000L
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 3_000L), tracker.onSnapshot("d", isFromCache = false))

        // Going offline again keeps the last confirmed time.
        now = 4_000L
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 3_000L), tracker.onSnapshot("c", isFromCache = true))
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
        assertEquals(failed, tracker.onSnapshot("a", isFromCache = false))
        assertEquals(failed, tracker.state)
    }

    @Test
    fun restart_returnsToLoadingAndKeepsLastSyncedAt() {
        reportAll(fromCache = false)
        tracker.onError(permissionDenied = false, offline = true)

        assertEquals(SyncState.Loading, tracker.restart())
        addAll()
        now = 5_000L
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 1_000L), reportAll(fromCache = true))
    }

    @Test
    fun reset_forNewSessionForgetsLastSyncedAt() {
        reportAll(fromCache = false)

        assertEquals(SyncState.Loading, tracker.reset())
        addAll()
        assertEquals(SyncState.Loading, tracker.onSnapshot("a", isFromCache = true))
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), reportAll(fromCache = true))
    }

    @Test
    fun listenerAddedAfterSync_isUnconfirmedNotLoading() {
        reportAll(fromCache = false)
        now = 2_000L
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 1_000L), tracker.add("group/g1"))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 2_000L), tracker.onSnapshot("group/g1", isFromCache = false))
        // Adding an already-active key changes nothing.
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 2_000L), tracker.add("group/g1"))
    }

    @Test
    fun listenerAddedWhileLoading_keepsLoadingUntilItReports() {
        keys.take(3).forEach { tracker.onSnapshot(it, isFromCache = false) }
        tracker.add("group/g1")
        assertEquals(SyncState.Loading, tracker.onSnapshot("d", isFromCache = false))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L), tracker.onSnapshot("group/g1", isFromCache = false))
    }

    @Test
    fun removedListener_noLongerBlocksAndLateSnapshotsAreIgnored() {
        tracker.add("group/g1")
        keys.forEach { tracker.onSnapshot(it, isFromCache = false) }
        assertEquals(SyncState.Loading, tracker.state)
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L), tracker.remove("group/g1"))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 1_000L), tracker.onSnapshot("group/g1", isFromCache = true))
    }
}
