package com.example.splitwise.domain.ledger

import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.split.SplitEngine
import com.example.splitwise.domain.split.SplitMethod
import com.example.splitwise.domain.split.SplitResult
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.random.Random

class LedgerCalculatorTest {
    private val calculator = LedgerCalculator()

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    /** An expense split equally by the [SplitEngine] (remainder to the lowest memberIds). */
    private fun equalExpense(id: String, total: Money, paidBy: String, members: List<String>, groupId: String? = "group"): Expense {
        val shares = (SplitEngine.allocate(total, SplitMethod.Equal(members)) as SplitResult.Allocated).shares
        return Expense(id, groupId, "Expense $id", total, paidBy, shares.map { Split(it.memberId, it.amount) })
    }

    @Test
    fun balancesRemainZeroSum() {
        val balances = calculator.balances(listOf(equalExpense("e", usd(3_000), "a", listOf("a", "b", "c"))), emptyList())

        val usdLedger = balances.getValue(Currencies.USD)
        assertEquals(0L, usdLedger.values.sumOf { it.minorUnits })
        assertEquals(usd(2_000), usdLedger["a"])
        assertEquals(usd(-1_000), usdLedger["b"])
    }

    @Test
    fun threeWayPennySplit_remainderToLowestMemberId_andSettlesToZero() {
        // $10.00 three ways: SplitEngine gives the leftover cent to the lowest memberId ("a").
        val expense = equalExpense("e", usd(1_000), "b", listOf("c", "b", "a"))
        assertEquals(listOf(Split("a", usd(334)), Split("b", usd(333)), Split("c", usd(333))), expense.splits)

        val ledger = calculator.balances(listOf(expense), emptyList()).getValue(Currencies.USD)
        assertEquals(usd(-334), ledger["a"])
        assertEquals(usd(667), ledger["b"])
        assertEquals(usd(-333), ledger["c"])

        val debts = calculator.simplifiedDebts(listOf(expense), emptyList(), groupId = "group")
        assertEquals(
            listOf(Debt("a", "b", usd(334), "group"), Debt("c", "b", usd(333), "group")),
            debts
        )

        val settlements = debts.mapIndexed { i, d -> Settlement("s$i", "group", d.fromMemberId, d.toMemberId, d.amount) }
        val settled = calculator.balances(listOf(expense), settlements).getValue(Currencies.USD)
        assertTrue(settled.values.all { it.isZero })
        assertTrue(calculator.simplifiedDebts(listOf(expense), settlements).isEmpty())
    }

    @Test
    fun twoCurrencies_areNeverMixed() {
        val dinner = equalExpense("usd", usd(1_000), "a", listOf("a", "b"))
        val taxi = equalExpense("pkr", pkr(1_000), "b", listOf("a", "b"))

        val balances = calculator.balances(listOf(dinner, taxi), emptyList())
        // In one currency a and b would cancel out; per currency they don't.
        assertEquals(listOf(Currencies.PKR, Currencies.USD), balances.keys.toList())
        assertEquals(usd(500), balances.getValue(Currencies.USD)["a"])
        assertEquals(pkr(-500), balances.getValue(Currencies.PKR)["a"])

        assertEquals(
            listOf(Debt("a", "b", pkr(500), null), Debt("b", "a", usd(500), null)),
            calculator.simplifiedDebts(listOf(dinner, taxi), emptyList())
        )
        assertEquals(
            listOf(pkr(-500), usd(500)),
            calculator.directBalance("a", "b", listOf(dinner.copy(groupId = null), taxi.copy(groupId = null)), emptyList())
        )
    }

    @Test
    fun splitInAnotherCurrency_throwsInsteadOfMixing() {
        val bad = Expense("e", null, "Bad", usd(1_000), "a", listOf(Split("a", usd(500)), Split("b", pkr(500))))
        assertFailsWith<IllegalArgumentException> { calculator.balances(listOf(bad), emptyList()) }
    }

    @Test
    fun directBalanceExcludesGroupActivity() {
        val direct = equalExpense("direct", usd(1_000), "me", listOf("me", "friend"), groupId = null)
        val group = equalExpense("group", usd(1_000), "me", listOf("me", "friend"), groupId = "shared-group")
        val payment = Settlement("s", null, "friend", "me", usd(200))

        assertEquals(listOf(usd(300)), calculator.directBalance("me", "friend", listOf(direct, group), listOf(payment)))
        assertEquals(listOf(usd(-300)), calculator.directBalance("friend", "me", listOf(direct, group), listOf(payment)))
        assertTrue(calculator.directBalance("me", "friend", listOf(group), emptyList()).isEmpty())
    }

    @Test
    fun simplifiedDebtsAreDeterministicAndPositive() {
        val expenses = listOf(equalExpense("e", usd(3_000), "a", listOf("a", "b", "c")))
        val first = calculator.simplifiedDebts(expenses, emptyList())
        val second = calculator.simplifiedDebts(expenses.reversed(), emptyList())
        assertEquals(first, second)
        assertTrue(first.all { it.amount.isPositive })
    }

    /** Property: for random expenses and settlements, every currency's ledger sums to exactly zero. */
    @Test
    fun zeroSumPerCurrency_overRandomSequences() {
        val random = Random(42)
        val members = listOf("a", "b", "c", "d", "e")
        val currencies = listOf(Currencies.USD, Currencies.PKR, Currencies.EUR)
        repeat(200) { round ->
            val expenses = mutableListOf<Expense>()
            val settlements = mutableListOf<Settlement>()
            repeat(random.nextInt(1, 15)) { i ->
                val currency = currencies.random(random)
                if (random.nextInt(4) == 0) {
                    val (from, to) = members.shuffled(random).take(2)
                    settlements += Settlement("s$round-$i", null, from, to, Money(random.nextLong(1, 1_000_000), currency))
                } else {
                    val participants = members.shuffled(random).take(random.nextInt(1, members.size + 1))
                    expenses += equalExpense("e$round-$i", Money(random.nextLong(1, 10_000_000), currency), members.random(random), participants)
                }
            }

            val balances = calculator.balances(expenses, settlements)
            for ((currency, ledger) in balances) {
                assertTrue(ledger.values.all { it.currency == currency })
                assertEquals(0L, ledger.values.sumOf { it.minorUnits }, "round $round, $currency")
            }

            // Simplified debts settle each currency exactly.
            val debts = calculator.simplifiedDebts(expenses, settlements)
            val payoffs = debts.mapIndexed { i, d -> Settlement("p$i", null, d.fromMemberId, d.toMemberId, d.amount) }
            val afterPayoff = calculator.balances(expenses, settlements + payoffs)
            assertTrue(afterPayoff.values.all { ledger -> ledger.values.all { it.isZero } }, "round $round")
            assertTrue(debts.all { it.amount.isPositive && it.fromMemberId != it.toMemberId })
            assertCurrencySorted(debts.map { it.amount.currency })
        }
    }

    private fun assertCurrencySorted(codes: List<CurrencyCode>) {
        assertEquals(codes.map { it.code }.sorted(), codes.map { it.code })
    }
}
