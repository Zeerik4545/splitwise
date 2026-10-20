package com.example.splitwise.data

import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** M6 on the in-memory repository: overpayment blocked, partial + idempotent payments, linked reversal rules. */
class SettlementsFakeTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    // Sample data: Sarah owes Alex (user_me) $7.00 directly (Blue Bottle Coffee).
    private fun DefaultSplitwiseRepository.owed() =
        SettlementPolicy.outstanding("user_sarah", "user_me", Currencies.USD, null, expenses.value, settlements.value)

    private fun message(result: Result<*>) = result.exceptionOrNull()?.message.orEmpty()

    @Test
    fun overpaymentIsRejectedBeforeWriting_partialAndRetryAreFine() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertEquals(usd(700), repo.owed())

        assertTrue(message(repo.addSettlement(Settlement(newId(), null, "user_sarah", "user_me", usd(701)))).contains("more than"))
        assertTrue(message(repo.addSettlement(Settlement(newId(), null, "user_me", "user_sarah", usd(100)))).contains("nothing to settle"))
        assertTrue(repo.settlements.value.isEmpty())

        val partial = Settlement(newId(), null, "user_sarah", "user_me", usd(500), note = "  cash ")
        val stored = repo.addSettlement(partial).getOrThrow()
        assertEquals("cash", stored.note)
        assertEquals("user_me", stored.createdBy)
        assertEquals(usd(200), repo.owed())
        // Same id again: one payment, still success (not an overpayment of the remaining $2).
        assertTrue(repo.addSettlement(partial).isSuccess)
        assertEquals(1, repo.settlements.value.size)
        // A reversal can't be smuggled in through addSettlement.
        assertTrue(repo.addSettlement(partial.copy(id = "reversal__x", reversalOf = "x", reason = "r")).isFailure)
    }

    @Test
    fun reverse_createsOneLinkedReversal_andRestoresTheBalance() = runTest {
        val repo = DefaultSplitwiseRepository()
        val payment = repo.addSettlement(Settlement(newId(), null, "user_sarah", "user_me", usd(700))).getOrThrow()
        assertTrue(repo.owed().isZero)

        assertTrue(message(repo.reverseSettlement(payment.id, "  ")).contains("why"))
        val reversal = repo.reverseSettlement(payment.id, "Never got it").getOrThrow()

        assertEquals(SettlementPolicy.reversalId(payment.id), reversal.id)
        assertEquals(payment.id, reversal.reversalOf)
        assertEquals("user_me" to "user_sarah", reversal.fromMemberId to reversal.toMemberId)
        assertEquals(payment, repo.settlements.value.single { it.id == payment.id }) // original never changes
        assertEquals(usd(700), repo.owed())

        assertTrue(message(repo.reverseSettlement(payment.id, "again")).contains("already reversed"))
        assertTrue(message(repo.reverseSettlement(reversal.id, "undo the undo")).contains("can't be reversed"))
        assertTrue(message(repo.reverseSettlement("missing", "x")).contains("not found"))
        assertEquals(2, repo.settlements.value.size)
    }

    @Test
    fun onlyThePayerOrRecipientCanReverse() = runTest {
        val repo = DefaultSplitwiseRepository()
        val payment = repo.addSettlement(Settlement(newId(), null, "user_sarah", "user_me", usd(300))).getOrThrow()
        repo.signIn("michael.b@example.com", "pass123456")

        assertTrue(message(repo.reverseSettlement(payment.id, "not mine")).contains("people in this payment"))
        assertEquals(1, repo.settlements.value.size)

        repo.signIn("sarah.chen@example.com", "pass123456")
        assertTrue(repo.reverseSettlement(payment.id, "duplicate").isSuccess)
    }
}
