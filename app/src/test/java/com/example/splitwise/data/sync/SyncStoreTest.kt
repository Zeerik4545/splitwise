package com.example.splitwise.data.sync

import com.example.splitwise.data.firebase.SyncTracker
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Last-sync time and queued-write persistence (per user, cleared on sign-out). */
class SyncStoreTest {

    private val kv = InMemoryStore()
    private val store = SyncStore(kv)

    private fun eur(minor: Long) = Money(minor, Currencies.EUR)

    private val dinner = Expense(
        id = "e1", groupId = "g1", title = "Dinner", total = eur(9_000), paidById = "me",
        splits = listOf(Split("me", eur(3_000)), Split("ana", eur(6_000))),
        category = ExpenseCategory.FOOD_AND_DRINKS, timestamp = 1_700_000_000_000, notes = "tip included",
        splitMethod = SplitMethodKind.SHARES, splitInputs = mapOf("me" to 1L, "ana" to 2L),
    )

    @Test
    fun lastSyncedAt_isPerUser_andSurvivesANewStoreInstance() {
        store.setLastSyncedAt("me", 42L)
        store.setLastSyncedAt("you", 7L)
        assertEquals(42L, SyncStore(kv).lastSyncedAt("me"))
        assertEquals(7L, SyncStore(kv).lastSyncedAt("you"))
        assertNull(store.lastSyncedAt("nobody"))
    }

    @Test
    fun clear_forgetsOnlyThatUser() {
        store.setLastSyncedAt("me", 42L)
        store.setWrites("me", listOf(QueuedWrite.expense(dinner)))
        store.setLastSyncedAt("you", 7L)

        store.clear("me")

        assertNull(store.lastSyncedAt("me"))
        assertTrue(store.writes("me").isEmpty())
        assertEquals(7L, store.lastSyncedAt("you"))
    }

    @Test
    fun expenseDraft_roundTripsThroughStorage() {
        val rejected = QueuedWrite.expense(dinner).copy(path = "expenses/e1", error = "denied")
        store.setWrites("me", listOf(rejected))

        val restored = SyncStore(kv).writes("me").single()
        assertEquals(rejected, restored)
        assertEquals(dinner, restored.expense!!.toExpense("e1"))
    }

    @Test
    fun unreadableData_isDropped() {
        kv.put("queuedWrites:me", "{not json")
        assertTrue(store.writes("me").isEmpty())
    }

    @Test
    fun syncTracker_startsANewSessionFromThePersistedTime() {
        val tracker = SyncTracker(clock = { 5_000L })
        tracker.restore(store.lastSyncedAt("me")) // nothing stored yet
        tracker.add("a")
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = null), tracker.onSnapshot("a", isFromCache = true))

        store.setLastSyncedAt("me", 1_000L)
        tracker.reset()
        tracker.restore(store.lastSyncedAt("me"))
        tracker.add("a")
        // Offline start: cached data is labelled with the last sync from the earlier run.
        assertEquals(SyncState.Synced(fromCache = true, lastSyncedAt = 1_000L), tracker.onSnapshot("a", isFromCache = true))
        assertEquals(SyncState.Synced(fromCache = false, lastSyncedAt = 5_000L), tracker.onSnapshot("a", isFromCache = false))
    }
}
