package com.example.splitwise.data

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseConflictException
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M5 contract on the in-memory fake: versioned edits, conflicts, soft delete, restore, history. */
class ExpenseEditsFakeTest {

    private fun usd(minor: Long) = Money(minor, Currencies.USD)

    private fun newDinner(repo: DefaultSplitwiseRepository, groupId: String = "group_apt") = Expense(
        id = newId(), groupId = groupId, title = "Dinner", total = usd(3_000), paidById = "user_me",
        splits = listOf(Split("user_me", usd(1_500)), Split("user_david", usd(1_500)))
    )

    @Test
    fun edit_bumpsVersion_recordsRevision_andStaleVersionConflicts() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()
        val created = repo.addExpense(newDinner(repo)).getOrThrow()
        assertEquals(1, created.version)

        val edited = repo.updateExpense(created.copy(title = "Team dinner"), expectedVersion = 1, reason = "Typo").getOrThrow()
        assertEquals(2, edited.version)
        assertEquals("Team dinner", repo.expenses.value.first { it.id == created.id }.title)
        val revision = repo.loadRevisions(created.id).getOrThrow().single()
        assertEquals(RevisionKind.EDITED, revision.kind)
        assertEquals("Dinner", revision.before.title)

        val stale = repo.updateExpense(created.copy(title = "Other"), expectedVersion = 1, reason = "Late edit")
        assertTrue(stale.exceptionOrNull() is ExpenseConflictException)
        assertEquals(2, (stale.exceptionOrNull() as ExpenseConflictException).latest.version)
    }

    @Test
    fun edit_requiresReason_andCreatorOrGroupOwner() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()
        val created = repo.addExpense(newDinner(repo)).getOrThrow()
        assertTrue(repo.updateExpense(created.copy(title = "X"), 1, reason = " ").isFailure)

        // Someone else's expense in a group owned by David: user_me may not edit it.
        val notMine = created.copy(id = newId())
        repo.addExpense(notMine).getOrThrow()
        val foreign = repo.expenses.value.first { it.id == notMine.id }.copy(createdBy = "user_david")
        assertFalse(com.example.splitwise.domain.ledger.ExpensePolicy.canModify(foreign, repo.getGroup("group_apt"), "user_me"))
    }

    @Test
    fun softDelete_hidesFromExpenses_andRestoreBringsItBack() = runBlocking<Unit> {
        val repo = DefaultSplitwiseRepository()
        val created = repo.addExpense(newDinner(repo)).getOrThrow()

        repo.deleteExpense(created.id).getOrThrow()
        assertTrue(repo.expenses.value.none { it.id == created.id })
        repo.deleteExpense(created.id).getOrThrow() // idempotent

        repo.restoreExpense(created.id).getOrThrow()
        val restored = repo.expenses.value.first { it.id == created.id }
        assertEquals(3, restored.version)
        assertFalse(restored.deleted)
        assertEquals(
            listOf(RevisionKind.RESTORED, RevisionKind.DELETED),
            repo.loadRevisions(created.id).getOrThrow().map { it.kind }
        )
    }
}
