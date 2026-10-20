package com.example.splitwise.debug

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoDataTest {
    private val me = "user_me"

    private fun owed(repo: DefaultSplitwiseRepository, group: String, from: String, to: String, cur: CurrencyCode) =
        SettlementPolicy.outstanding(from, to, cur, group, repo.expenses.value, repo.settlements.value)

    @Test
    fun seededDataMeetsTaskPreconditions_andIsIdempotent() = runTest {
        val repo = DefaultSplitwiseRepository()
        val summary = DemoSeeder.seed(repo, me)
        assertTrue(summary, summary.endsWith("Done, no errors."))
        val plan = DemoData.build(me)
        val flat = plan.groups[0].id

        assertEquals(Money(3112, Currencies.USD), owed(repo, flat, me, "guest_amina", Currencies.USD))
        assertTrue(owed(repo, flat, me, "guest_ben", Currencies.USD) >= Money(2500, Currencies.USD))
        assertEquals(Money(8437, Currencies.USD), repo.expenses.value.single { it.title == "Pizza night" }.total)
        val groupIds = plan.groups.map { it.id }
        assertEquals(setOf(Currencies.USD, Currencies.EUR), repo.groups.value.filter { it.id in groupIds }.map { it.currency }.toSet())
        assertEquals(15, plan.expenses.size)
        assertEquals(4, plan.expenses.map { it.splitMethod }.toSet().size)
        assertEquals(2, repo.settlements.value.count { !it.isReversal })
        assertEquals(1, repo.settlements.value.count { it.isReversal })

        val before = repo.expenses.value.size to repo.settlements.value.size
        DemoSeeder.seed(repo, me)
        assertEquals(before, repo.expenses.value.size to repo.settlements.value.size)
    }
}
