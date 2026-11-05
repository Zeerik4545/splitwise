package com.example.splitwise.debug

import com.example.splitwise.data.AddFriendResult
import com.example.splitwise.data.SplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.split.SplitEngine
import com.example.splitwise.domain.split.SplitMethod
import com.example.splitwise.domain.split.SplitResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

/** Debug-only usability-test data (docs/beta/USABILITY_TEST_KIT.md), seeded by Android's DemoDataActivity and iOS debug builds launched with -seedDemoData. Ids are fixed per user, so re-running never duplicates. */
data class DemoPlan(
    val groups: List<Group>,
    val expenses: List<Expense>,
    val payments: List<Settlement>,
    /** Payment id to reverse, and why. */
    val reversal: Pair<String, String>,
)

object DemoData {
    private const val DAY = 86_400_000L

    /**
     * Registered test accounts (created in the Auth emulator, password demo1234) that become the user's friends:
     * Sara Malik, Ali Khan (phone +923001112233) and Zara Ahmed, in that order.
     */
    val FRIEND_EMAILS = listOf("sara@test.dev", "ali@test.dev", "zara@test.dev")

    /**
     * People: Flatmates = you, Amina, Ben. Book Club = you, Dara, Eli, Farah. Beach Trip (EUR) = you, Gus, Hana, Ivan.
     * Flatmates is built so you owe Amina exactly USD 31.12 (3 expenses) and Ben USD 30.00 (task 5).
     * With all three [friends] (uids, in [FRIEND_EMAILS] order): Weekend Trip (PKR) with them, plus direct expenses with
     * Ali and Zara, so the People tab has balances and Ali has two places to settle (the trip and direct).
     */
    fun build(userId: String, now: Long = Clock.System.now().toEpochMilliseconds(), friends: List<String> = emptyList()): DemoPlan {
        val p = "demo_${userId.take(8)}_"
        val flat = p + "flatmates"; val club = p + "bookclub"; val beach = p + "beach"
        fun guest(n: String) = Guest("guest_${n.lowercase()}", n)
        val amina = guest("Amina").id; val ben = guest("Ben").id
        val dara = guest("Dara").id; val eli = guest("Eli").id; val farah = guest("Farah").id
        val gus = guest("Gus").id; val hana = guest("Hana").id; val ivan = guest("Ivan").id

        val groups = mutableListOf(
            Group(flat, "Flatmates", GroupCategory.HOME, Currencies.USD, listOf(userId), userId, listOf(guest("Amina"), guest("Ben"))),
            Group(beach, "Beach Trip", GroupCategory.TRIP, Currencies.EUR, listOf(userId), userId, listOf(guest("Gus"), guest("Hana"), guest("Ivan"))),
            Group(club, "Book Club", GroupCategory.OTHER, Currencies.USD, listOf(userId), userId, listOf(guest("Dara"), guest("Eli"), guest("Farah"))),
        )

        var n = 0
        fun expense(
            key: String, group: String?, cur: CurrencyCode, title: String, minor: Long, payer: String, method: SplitMethod,
            cat: ExpenseCategory, daysAgo: Int,
        ): Expense {
            val total = Money(minor, cur)
            val shares = (SplitEngine.allocate(total, method) as SplitResult.Allocated).shares
            val kind: SplitMethodKind
            val inputs: Map<String, Long>
            when (method) {
                is SplitMethod.Equal -> { kind = SplitMethodKind.EQUAL; inputs = emptyMap() }
                is SplitMethod.Exact -> { kind = SplitMethodKind.EXACT; inputs = method.amountsMinor }
                is SplitMethod.Percentage -> { kind = SplitMethodKind.PERCENTAGE; inputs = method.basisPoints.mapValues { it.value.toLong() } }
                is SplitMethod.Shares -> { kind = SplitMethodKind.SHARES; inputs = method.weights.mapValues { it.value.toLong() } }
            }
            return Expense(
                id = p + key, groupId = group, title = title, total = total, paidById = payer,
                splits = shares.map { Split(it.memberId, it.amount) }, category = cat,
                timestamp = now - daysAgo * DAY - (n++) * 60_000L, splitMethod = kind, splitInputs = inputs,
            )
        }
        val u = userId; val usd = Currencies.USD; val eur = Currencies.EUR
        val food = ExpenseCategory.FOOD_AND_DRINKS; val groc = ExpenseCategory.GROCERIES
        val bills = ExpenseCategory.RENT_AND_UTILITIES; val fun_ = ExpenseCategory.ENTERTAINMENT

        val expenses = mutableListOf(
            // Flatmates: you -> Amina 52.00/2 + 22.24/2 - 12.00/2 = 31.12; you -> Ben 60.00 * 50% = 30.00.
            expense("groceries", flat, usd, "Groceries", 5200, amina, SplitMethod.Equal(listOf(u, amina)), groc, 12),
            expense("cleaning", flat, usd, "Cleaning supplies", 2224, amina, SplitMethod.Equal(listOf(u, amina)), bills, 9),
            expense("buspass", flat, usd, "Bus pass top-up", 1200, u, SplitMethod.Equal(listOf(u, amina)), ExpenseCategory.TRANSPORT, 6),
            expense("internet", flat, usd, "Internet", 6000, ben, SplitMethod.Percentage(mapOf(u to 5000, ben to 5000)), bills, 15),
            // Book Club (USD): "Pizza night" is the mistyped one (should have been 83.47).
            expense("pizza", club, usd, "Pizza night", 8437, u, SplitMethod.Equal(listOf(u, dara, eli, farah)), food, 5),
            expense("snacks", club, usd, "Book swap snacks", 3600, dara, SplitMethod.Shares(mapOf(u to 1, dara to 1, eli to 2, farah to 2)), food, 11),
            expense("venue", club, usd, "Venue donation", 5000, eli, SplitMethod.Percentage(mapOf(u to 4000, dara to 2000, eli to 2000, farah to 2000)), fun_, 20),
            expense("coffee", club, usd, "Coffee run", 1800, farah, SplitMethod.Equal(listOf(u, farah)), food, 3),
            expense("books", club, usd, "Used books", 4500, u, SplitMethod.Exact(mapOf(u to 1500, dara to 1500, eli to 1500)), ExpenseCategory.SHOPPING, 25),
            // Beach Trip (EUR): you are the only net creditor.
            expense("villa", beach, eur, "Villa deposit", 40000, u, SplitMethod.Equal(listOf(u, gus, hana, ivan)), bills, 40),
            expense("seafood", beach, eur, "Seafood lunch", 9650, hana, SplitMethod.Exact(mapOf(u to 3000, gus to 2550, hana to 2000, ivan to 2100)), food, 36),
            expense("fuel", beach, eur, "Fuel", 6000, gus, SplitMethod.Shares(mapOf(u to 1, gus to 1, hana to 1, ivan to 1)), ExpenseCategory.TRANSPORT, 35),
            expense("boat", beach, eur, "Boat rental", 12000, ivan, SplitMethod.Equal(listOf(u, hana, ivan)), fun_, 34),
            expense("sunscreen", beach, eur, "Sunscreen", 2400, u, SplitMethod.Equal(listOf(u, gus, hana, ivan)), ExpenseCategory.SHOPPING, 33),
            expense("icecream", beach, eur, "Ice cream", 1440, hana, SplitMethod.Equal(listOf(u, gus, hana, ivan)), food, 32),
        )
        if (friends.size == FRIEND_EMAILS.size) {
            val (sara, ali, zara) = friends
            val weekend = p + "weekend"; val pkr = Currencies.PKR; val all = listOf(u, sara, ali, zara)
            groups += Group(weekend, "Weekend Trip", GroupCategory.TRIP, pkr, all, userId, emptyList())
            expenses += listOf(
                expense("hotel", weekend, pkr, "Hotel", 3_000_000, u, SplitMethod.Equal(all), bills, 4),
                expense("dinner", weekend, pkr, "Dinner", 800_000, ali, SplitMethod.Equal(all), food, 3),
                expense("trip_fuel", weekend, pkr, "Fuel", 600_000, zara, SplitMethod.Equal(listOf(u, zara)), ExpenseCategory.TRANSPORT, 3),
                expense("movie", null, pkr, "Movie tickets", 240_000, u, SplitMethod.Equal(listOf(u, ali)), fun_, 2),
                expense("lunch", null, pkr, "Lunch", 180_000, zara, SplitMethod.Equal(listOf(u, zara)), food, 1),
            )
        }
        val payments = listOf(
            Settlement(p + "pay_gus", beach, gus, u, Money(5000, eur), now - 20 * DAY, note = "Cash at the airport"),
            Settlement(p + "pay_hana", beach, hana, u, Money(3000, eur), now - 19 * DAY, note = "Bank transfer"),
        )
        return DemoPlan(groups, expenses, payments, payments[1].id to "Hana paid by card instead")
    }
}

/** Runs [DemoData] through the repository's normal APIs. Safe to run again: creates are idempotent by id. */
object DemoSeeder {
    suspend fun seed(repo: SplitwiseRepository, userId: String, log: (String) -> Unit = {}): String {
        val errors = mutableListOf<String>()
        fun <T> Result<T>.note(what: String) {
            exceptionOrNull()?.let { errors += "$what: ${it.message}"; log("FAILED $what: ${it.message}") }
        }
        // Friends first: only accounts that exist (never an invitation), linked both ways like Add friend does.
        withTimeoutOrNull(10_000) { while (repo.members.value.size < 2) delay(200) }
        val friends = DemoData.FRIEND_EMAILS.mapNotNull { email ->
            val member = repo.members.value.find { it.email == email } ?: return@mapNotNull null.also { log("No account for $email") }
            when (val r = repo.addFriendByEmail(email)) {
                is AddFriendResult.Success, is AddFriendResult.AlreadyFriends -> member.id
                else -> null.also { errors += "friend $email: $r" }
            }
        }
        val plan = DemoData.build(userId, friends = friends)

        plan.groups.forEach { repo.createGroup(it, emptyList()).note("group ${it.name}") }
        plan.expenses.forEach { repo.addExpense(it).note("expense ${it.title}") }
        // Payments are checked against the ledger the repository has loaded, so wait for the expenses to show up.
        val expenseIds = plan.expenses.map { it.id }
        withTimeoutOrNull(15_000) { while (!repo.expenses.value.map { it.id }.containsAll(expenseIds)) delay(200) }
        plan.payments.forEach { repo.addSettlement(it).note("payment ${it.note}") }
        val paymentIds = plan.payments.map { it.id }
        withTimeoutOrNull(15_000) { while (!repo.settlements.value.map { it.id }.containsAll(paymentIds)) delay(200) }
        val (reversed, why) = plan.reversal
        if (repo.settlements.value.none { it.reversalOf == reversed }) repo.reverseSettlement(reversed, why).note("reversal")

        return summary(plan, errors)
    }

    private fun summary(plan: DemoPlan, errors: List<String>) = buildString {
        appendLine("Demo data: ${plan.groups.size} groups, ${plan.expenses.size} expenses, ${plan.payments.size} payments, 1 reversal")
        plan.groups.forEach { g ->
            appendLine("- ${g.name} (${g.currency}): ${plan.expenses.count { it.groupId == g.id }} expenses, guests ${g.guests.joinToString { it.name }}")
        }
        appendLine("Task starts: you owe Amina USD 31.12 and Ben USD 30.00 (Flatmates); \"Pizza night\" 84.37 in Book Club.")
        if (plan.groups.any { it.name == "Weekend Trip" }) appendLine("Friends: Sara Malik, Ali Khan (+923001112233), Zara Ahmed; Weekend Trip + direct expenses with Ali and Zara.")
        append(if (errors.isEmpty()) "Done, no errors." else "Errors:\n" + errors.joinToString("\n"))
    }
}
