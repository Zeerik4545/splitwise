package com.example.splitwise.data.sync

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Confirmed / Pending outcomes and the rejected-write lifecycle, on virtual time with a hand-driven server ack. */
@OptIn(ExperimentalCoroutinesApi::class)
class PendingWritesTest {

    private val kv = InMemoryStore()
    private val store = SyncStore(kv)
    private var online = true
    private val write = QueuedWrite(QueuedWrite.Kind.SETTLEMENT, "s1", path = "settlements/s1")

    private fun TestScope.writes(userId: String = "me") =
        PendingWrites(CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)), { online }, store, ackTimeoutMs = 3_000)
            .also { it.bind(userId) }

    @Test
    fun ackInTime_isConfirmed_andLeavesNoRecord() = runTest {
        val writes = writes()
        val ack = CompletableDeferred<Unit>()
        launch { delay(1_000); ack.complete(Unit) }

        assertEquals(WriteOutcome.Confirmed, writes.submit(write) { ack.await() })
        assertEquals(1_000L, currentTime)
        assertTrue(store.writes("me").isEmpty())
    }

    @Test
    fun noAckWhileOnline_isPendingAfterTheTimeout_thenConfirmedLater() = runTest {
        val writes = writes()
        val ack = CompletableDeferred<Unit>()

        assertEquals(WriteOutcome.Pending, writes.submit(write) { ack.await() })
        assertEquals(3_000L, currentTime)
        // Waiting: persisted so a restart can recheck it, not rejected.
        assertEquals(listOf(write), store.writes("me"))
        assertTrue(writes.rejected.value.isEmpty())

        ack.complete(Unit)
        advanceUntilIdle()
        assertTrue(store.writes("me").isEmpty())
    }

    @Test
    fun offline_isPendingAtOnce_andALaterRejectionBecomesARepairRecord() = runTest {
        online = false
        val writes = writes()
        val ack = CompletableDeferred<Unit>()

        assertEquals(WriteOutcome.Pending, writes.submit(write) { ack.await() })
        assertEquals(0L, currentTime)

        ack.completeExceptionally(IllegalStateException("PERMISSION_DENIED"))
        advanceUntilIdle()
        val rejected = writes.rejected.value.single()
        assertEquals(write.copy(error = "PERMISSION_DENIED"), rejected)
        // Survives a restart.
        assertEquals(listOf(rejected), writes().rejected.value)
    }

    @Test
    fun failureBeforeTheServer_isThrownToTheCaller() = runTest {
        val writes = writes()
        try {
            writes.submit(write) { throw IllegalArgumentException("Amount must be positive") }
            fail("expected the validation error")
        } catch (e: IllegalArgumentException) {
            assertEquals("Amount must be positive", e.message)
        }
        assertTrue(store.writes("me").isEmpty())
    }

    @Test
    fun retryWithTheSameId_replacesTheRejection_andDiscardRemovesOne() = runTest {
        online = false
        val writes = writes()
        val other = write.copy(id = "s2")
        val acks = List(2) { CompletableDeferred<Unit>() }
        writes.submit(write) { acks[0].await() }
        writes.submit(other) { acks[1].await() }
        acks.forEach { it.completeExceptionally(IllegalStateException("denied")) }
        advanceUntilIdle()
        assertEquals(listOf("s1", "s2"), writes.rejected.value.map { it.id })

        online = true
        assertEquals(WriteOutcome.Confirmed, writes.submit(write) { })
        assertEquals(listOf("s2"), writes.rejected.value.map { it.id })

        writes.discard("s2")
        assertTrue(writes.rejected.value.isEmpty())
        assertTrue(store.writes("me").isEmpty())
    }

    @Test
    fun recheckAfterRestart_settlesWritesAnEarlierRunLeftWaiting() = runTest {
        val landed = write.copy(id = "a", path = "expenses/a")
        val missing = write.copy(id = "b", path = "expenses/b")
        val unknown = write.copy(id = "c", path = "expenses/c")
        val noPath = write.copy(id = "d", path = null)
        store.setWrites("me", listOf(landed, missing, unknown, noPath))
        val writes = writes()
        var flushed = false

        writes.recheck(flush = { flushed = true }) { path ->
            when (path) {
                "expenses/a" -> true
                "expenses/b" -> false
                else -> error("still offline")
            }
        }

        assertTrue(flushed)
        assertEquals(listOf(missing.copy(error = PendingWrites.REJECTED)), writes.rejected.value)
        assertEquals(listOf(unknown, missing.copy(error = PendingWrites.REJECTED)), store.writes("me"))
    }

    @Test
    fun onConfirmed_firesOnceTheServerHasIt_nowLaterOrAfterARestart_neverForARejection() = runTest {
        val confirmed = mutableListOf<String>()
        val writes = PendingWrites(CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)), { online }, store, 3_000) {
            confirmed += it.id
        }.also { it.bind("me") }

        writes.submit(write.copy(id = "now")) { }
        online = false
        val later = CompletableDeferred<Unit>()
        val denied = CompletableDeferred<Unit>()
        writes.submit(write.copy(id = "later")) { later.await() }
        writes.submit(write.copy(id = "denied")) { denied.await() }
        assertEquals(listOf("now"), confirmed)
        later.complete(Unit)
        denied.completeExceptionally(IllegalStateException("denied"))
        advanceUntilIdle()
        assertEquals(listOf("now", "later"), confirmed)

        store.setWrites("me", listOf(write.copy(id = "landed", path = "expenses/landed"), write.copy(id = "lost", path = "expenses/lost")))
        writes.bind("me")
        writes.recheck(flush = {}) { path -> path == "expenses/landed" }
        assertEquals(listOf("now", "later", "landed"), confirmed)
    }

    @Test
    fun aLateAnswerAfterSignOut_doesNotTouchTheNextUser() = runTest {
        online = false
        val writes = writes()
        val ack = CompletableDeferred<Unit>()
        writes.submit(write) { ack.await() }

        writes.bind("someone-else")
        ack.completeExceptionally(IllegalStateException("denied"))
        advanceUntilIdle()

        assertTrue(writes.rejected.value.isEmpty())
        assertTrue(store.writes("someone-else").isEmpty())
    }
}
