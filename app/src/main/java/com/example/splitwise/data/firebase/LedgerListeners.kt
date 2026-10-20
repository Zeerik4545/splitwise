package com.example.splitwise.data.firebase

import android.util.Log
import com.example.splitwise.data.SyncState
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal const val LOG_TAG = "FirestoreSplitwise"

/** A collection kept in sync by a realtime listener scoped to the signed-in user. */
internal interface RealtimeCollection {
    /** Collection name, used in logs. */
    val name: String
    fun query(userId: String): Query
    /** Maps the snapshot's documents and publishes them. */
    fun onSnapshot(snapshot: QuerySnapshot)
}

/**
 * Owns attach / stop / retry of the ledger listeners and folds their snapshot metadata into
 * [syncState] through [SyncTracker]. An error from any listener stops all of them and reports
 * [SyncState.Failed]; [retry] starts them again.
 */
internal class LedgerListeners(private val collections: List<RealtimeCollection>) {

    // Loading until all listeners have reported.
    private val tracker = SyncTracker(listenerCount = collections.size)
    private val _syncState = MutableStateFlow<SyncState>(SyncState.Loading)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val registrations = mutableListOf<ListenerRegistration>()

    /** The user the listeners are scoped to; null when signed out. */
    var activeUserId: String? = null
        private set

    fun start(userId: String) {
        activeUserId = userId
        attach()
    }

    fun retry() {
        if (activeUserId == null) return
        stop()
        attach()
    }

    fun stop() {
        registrations.forEach { it.remove() }
        registrations.clear()
    }

    /** Signed out / closed: no active user, no listeners. */
    fun detach() {
        activeUserId = null
        stop()
    }

    /** New session: forget the previous session's sync status. */
    fun resetSync() {
        _syncState.value = tracker.reset()
    }

    private fun attach() {
        val userId = activeUserId ?: error("Realtime listeners require an authenticated user")
        if (registrations.isNotEmpty()) return
        _syncState.value = tracker.restart()
        collections.forEachIndexed { index, collection -> registrations += listen(collection, index, userId) }
    }

    /**
     * [RealtimeCollection.onSnapshot] is skipped on metadata-only callbacks (cache -> server
     * confirmation) after the first snapshot. Every snapshot feeds [tracker].
     */
    private fun listen(collection: RealtimeCollection, index: Int, userId: String): ListenerRegistration {
        var first = true
        return collection.query(userId).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) {
                Log.e(LOG_TAG, "Error listening to ${collection.name}", error)
                // Firestore has already detached this listener; stop the rest so retry() starts clean.
                stop()
                _syncState.value = tracker.onError(
                    permissionDenied = error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    offline = error.code == FirebaseFirestoreException.Code.UNAVAILABLE
                )
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            // documentChanges excludes metadata-only changes, so an empty list means nothing to re-map.
            if (first || snapshot.documentChanges.isNotEmpty()) collection.onSnapshot(snapshot)
            first = false
            _syncState.value = tracker.onSnapshot(index, snapshot.metadata.isFromCache)
        }
    }
}
