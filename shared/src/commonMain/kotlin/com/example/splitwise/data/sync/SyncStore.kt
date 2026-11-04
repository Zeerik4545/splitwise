package com.example.splitwise.data.sync

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Minimal string storage so [SyncStore] runs on SharedPreferences on Android ([SharedPreferencesStore]),
 * NSUserDefaults on iOS ([UserDefaultsStore]) and on a map in tests.
 */
interface KeyValueStore {
    fun get(key: String): String?
    /** null removes the key. */
    fun put(key: String, value: String?)
}

class InMemoryStore : SynchronizedObject(), KeyValueStore {
    private val map = HashMap<String, String>()
    override fun get(key: String): String? = synchronized(this) { map[key] }
    override fun put(key: String, value: String?) {
        synchronized(this) { if (value == null) map.remove(key) else map.put(key, value) }
    }
}

/**
 * Per-user sync bookkeeping that must survive restarts: when the ledger last synced with the server,
 * and the [QueuedWrite]s still waiting or rejected. Cleared on sign-out (it holds the user's drafts).
 */
class SyncStore(private val kv: KeyValueStore) {

    fun lastSyncedAt(userId: String): Long? = kv.get(lastSyncKey(userId))?.toLongOrNull()

    fun setLastSyncedAt(userId: String, at: Long) = kv.put(lastSyncKey(userId), at.toString())

    /** Unreadable data (e.g. from an older format) is dropped rather than crashing the app. */
    fun writes(userId: String): List<QueuedWrite> =
        kv.get(writesKey(userId))?.let { runCatching { json.decodeFromString<List<QueuedWrite>>(it) }.getOrNull() }.orEmpty()

    fun setWrites(userId: String, writes: List<QueuedWrite>) =
        kv.put(writesKey(userId), if (writes.isEmpty()) null else json.encodeToString(writes))

    fun clear(userId: String) {
        kv.put(lastSyncKey(userId), null)
        kv.put(writesKey(userId), null)
    }

    private fun lastSyncKey(userId: String) = "lastSyncedAt:$userId"
    private fun writesKey(userId: String) = "queuedWrites:$userId"

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
