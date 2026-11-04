package com.example.splitwise.domain.activity

import com.example.splitwise.data.DefaultSplitwiseRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/** The part of ActivityTest that needs the fake repository. */
class ActivityRepositoryTest {

    @Test
    fun fake_deletedExpenses_trackDeleteAndRestore_andStayOutOfExpenses() = runTest {
        val repo = DefaultSplitwiseRepository()
        assertTrue(repo.deletedExpenses.value.isEmpty())

        repo.deleteExpense("exp_1").getOrThrow()
        val deleted = repo.deletedExpenses.value.single()
        assertEquals("exp_1", deleted.id)
        assertTrue(deleted.deleted)
        assertEquals(2, deleted.version)
        assertTrue(repo.expenses.value.none { it.id == "exp_1" })

        repo.restoreExpense("exp_1").getOrThrow()
        assertTrue(repo.deletedExpenses.value.isEmpty())
        assertTrue(repo.expenses.value.any { it.id == "exp_1" })
    }
}
