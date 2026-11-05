package com.example.splitwise.data.firebase

import com.example.splitwise.data.LogLevel
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.log
import com.example.splitwise.data.sync.SyncStore
import dev.gitlive.firebase.firestore.FirebaseFirestoreException
import dev.gitlive.firebase.firestore.FirestoreExceptionCode
import dev.gitlive.firebase.firestore.Query
import dev.gitlive.firebase.firestore.QuerySnapshot
import dev.gitlive.firebase.firestore.code
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val LOG_TAG = "FirestoreSplitwise"

/**
 * One realtime query. [key] identifies it across reconciliations (same key = same listener, kept
 * attached). [onSnapshot] maps and publishes the documents; [onRemoved] drops what this query
 * contributed once it is no longer wanted (e.g. the user left the group it covers).
 * [dropOnDenied]: a PERMISSION_DENIED detaches only this query instead of failing the sync, for
 * queries whose access is expected to end (a group the user just left or was removed from).
 */
internal class LiveQuery(
    val key: String,
    val query: Query,
    val dropOnDenied: Boolean = false,
    /** Also deliver metadata-only snapshots (pending write -> server-confirmed) to [onSnapshot]. */
    val includeMetadataChanges: Boolean = false,
    val onRemoved: () -> Unit = {},
    val onSnapshot: (QuerySnapshot) -> Unit
)

/**
 * Owns attach / reconcile / stop / retry of the ledger listeners and folds their snapshot metadata
 * into [syncState] through [SyncTracker]. [queriesFor] returns the queries wanted right now for the
 * signed-in user (it depends on their groups and verified email); [reconcile] attaches the new ones
 * and detaches the ones no longer wanted, leaving the rest alone. An error from any listener stops
 * all of them and reports [SyncState.Failed]; [retry] starts them again.
 */
internal class LedgerListeners(
    private val queriesFor: (userId: String) -> List<LiveQuery>,
    /** M8: persists the last server sync per user, so it survives restarts. */
    private val store: SyncStore? = null
) {

    private val tracker = SyncTracker()
    private val _syncState = MutableStateFlow<SyncState>(SyncState.Loading)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    // ---- M8 ----
    // Documents with local writes the server hasn't acknowledged yet, per listener (doc ids are unique app-wide).
    private val pendingByKey = mutableMapOf<String, Set<String>>()
    private val _pendingIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingIds: StateFlow<Set<String>> = _pendingIds.asStateFlow()
    private var savedLastSync: Long? = null

    private fun setPending(key: String, ids: Set<String>?) {
        if (ids.isNullOrEmpty()) pendingByKey.remove(key) else pendingByKey[key] = ids
        _pendingIds.value = pendingByKey.values.flatten().toSet()
    }

    /** Publishes [state] and persists a new server sync time. */
    private fun publish(state: SyncState) {
        _syncState.value = state
        val at = (state as? SyncState.Synced)?.lastSyncedAt ?: return
        val userId = activeUserId ?: return
        if (at != savedLastSync) store?.setLastSyncedAt(userId, at)
        savedLastSync = at
    }

    // A listener is a collection of the query's snapshots on the main thread; cancelling the job removes the listener.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private class Active(val spec: LiveQuery, var registration: Job?)

    // Wanted queries by key. A stopped (failed) listener stays here with no registration, so its
    // data is kept until retry() re-attaches it.
    private val active = mutableMapOf<String, Active>()

    /** The user the listeners are scoped to; null when signed out. */
    var activeUserId: String? = null
        private set

    fun start(userId: String) {
        activeUserId = userId
        tracker.restore(store?.lastSyncedAt(userId))
        _syncState.value = tracker.restart()
        reconcile()
    }

    fun retry() {
        if (activeUserId == null) return
        stop()
        _syncState.value = tracker.restart()
        reconcile()
    }

    /** Re-evaluates [queriesFor]: attaches new queries, detaches unwanted ones. No-op after a failure (wait for [retry]). */
    fun reconcile() {
        val userId = activeUserId ?: return
        if (tracker.state is SyncState.Failed) return
        val wanted = queriesFor(userId).associateBy { it.key }
        for (key in active.keys - wanted.keys) remove(key)
        for (spec in wanted.values) {
            if (active[spec.key]?.registration != null) continue
            _syncState.value = tracker.add(spec.key)
            active[spec.key] = Active(spec, listen(spec))
        }
    }

    fun stop() {
        active.values.forEach { it.registration?.cancel(); it.registration = null }
    }

    /** Signed out / closed: no active user, no listeners. */
    fun detach() {
        activeUserId = null
        stop()
        active.clear()
        pendingByKey.clear()
        _pendingIds.value = emptySet()
        savedLastSync = null
    }

    /** New session: forget the previous session's sync status. */
    fun resetSync() {
        _syncState.value = tracker.reset()
    }

    private fun remove(key: String) {
        val removed = active.remove(key) ?: return
        removed.registration?.cancel()
        removed.spec.onRemoved()
        setPending(key, null)
        publish(tracker.remove(key))
    }

    /**
     * [LiveQuery.onSnapshot] is skipped on metadata-only callbacks (cache -> server confirmation)
     * after the first snapshot. Every snapshot feeds [tracker].
     */
    private fun listen(spec: LiveQuery): Job {
        var first = true
        return scope.launch {
            try {
                spec.query.snapshots(includeMetadataChanges = true).collect { snapshot ->
                    // documentChanges excludes metadata-only changes, so an empty list means nothing to re-map.
                    if (first || spec.includeMetadataChanges || snapshot.documentChanges.isNotEmpty()) spec.onSnapshot(snapshot)
                    first = false
                    setPending(spec.key, snapshot.documents.filter { it.metadata.hasPendingWrites }.mapTo(HashSet()) { it.id })
                    publish(tracker.onSnapshot(spec.key, snapshot.metadata.isFromCache))
                }
            } catch (error: FirebaseFirestoreException) {
                val denied = error.code == FirestoreExceptionCode.PERMISSION_DENIED
                if (denied && spec.dropOnDenied) {
                    log(LogLevel.WARN, LOG_TAG, "Access to ${spec.key} ended; detaching it")
                    remove(spec.key)
                    return@launch
                }
                log(LogLevel.ERROR, LOG_TAG, "Error listening to ${spec.key}", error)
                // Firestore has already detached this listener; stop the rest so retry() starts clean.
                stop()
                _syncState.value = tracker.onError(
                    permissionDenied = denied,
                    offline = error.code == FirestoreExceptionCode.UNAVAILABLE
                )
            }
        }
    }
}
