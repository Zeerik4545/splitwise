package com.example.splitwise.data.sync

import android.content.SharedPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Minimal string storage so [SyncStore] runs on SharedPreferences in the app and on a map in tests. */
interface KeyValueStore {
    fun get(key: String): String?
    /** null removes the key. */
    fun put(key: String, value: String?)
}

class SharedPreferencesStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String?) = prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
}

class InMemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    @Synchronized override fun get(key: String): String? = map[key]
    @Synchronized override fun put(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
}

/**
 * Per-user sync bookkeeping that must survive restarts: when the ledger last synced with the server,
 * and the [QueuedWrite]s still waiting or rejected. Cleared on sign-out (it holds the user's drafts).
 */
internal class SyncStore(private val kv: KeyValueStore) {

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
