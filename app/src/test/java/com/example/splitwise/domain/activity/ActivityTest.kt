package com.example.splitwise.domain.activity

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Pure tests for the M7 event model, filters, search, day grouping and paging. */
class ActivityTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val karachi = TimeZone.getTimeZone("Asia/Karachi") // UTC+5, no DST

    private fun usd(minor: Long) = Money(minor, Currencies.USD)
    private fun pkr(minor: Long) = Money(minor, Currencies.PKR)

    private val me = Member("me", "Alex", "alex@example.com", isCurrentUser = true)
    private val sarah = Member("sarah", "Sarah Chen", "sarah@example.com")
    private val kenji = Member("guest_kenji", "Kenji", isGuest = true)
    private val tokyo = Group("g1", "Tokyo Trip", memberIds = listOf("me", "sarah"), guests = listOf(Guest("guest_kenji", "Kenji")))
    private val lahore = Group("g2", "Lahore Visit", currency = Currencies.PKR, memberIds = listOf("me"))
    private val people = listOf(me, sarah, kenji)

    private fun expense(
        id: String, title: String = id, groupId: String? = "g1", total: Money = usd(1_000), paidBy: String = "me",
        timestamp: Long = 1_000, notes: String = "", version: Int = 1, deleted: Boolean = false,
        updatedBy: String = "", updatedAt: Long? = null, splitWith: String = "sarah",
    ) = Expense(
        id = id, groupId = groupId, title = title, total = total, paidById = paidBy,
        splits = listOf(Split(paidBy, total), Split(splitWith, Money.zero(total.currency))),
        timestamp = timestamp, notes = notes, createdBy = "me", version = version, deleted = deleted,
        updatedBy = updatedBy, updatedAt = updatedAt,
    )

    private fun events(
        expenses: List<Expense> = emptyList(), deleted: List<Expense> = emptyList(),
        settlements: List<Settlement> = emptyList(), groups: List<Group> = listOf(tokyo, lahore),
    ) = buildActivityEvents(expenses, deleted, settlements, people, groups)

    // ---- event building ----

    @Test
    fun build_classifiesAddedEditedDeletedAndPayments() {
        val list = events(
            expenses = listOf(expense("a", timestamp = 4_000), expense("b", timestamp = 3_000, version = 3, updatedBy = "sarah", updatedAt = 5_000)),
            deleted = listOf(expense("c", deleted = true, version = 2, updatedBy = "sarah", updatedAt = 6_000)),
            settlements = listOf(Settlement("s", "g1", "sarah", "me", usd(500), timestamp = 2_000, createdBy = "sarah")),
        )
        assertEquals(listOf("c", "b", "a", "s"), list.map { it.id }) // newest first; edit/delete use updatedAt
        assertTrue(list[0] is ActivityEvent.ExpenseDeleted)
        assertEquals(ActivityStatus.DELETED, list[0].status)
        assertTrue(list[1] is ActivityEvent.ExpenseEdited)
        assertEquals(ActivityStatus.EDITED, list[1].status)
        assertEquals("sarah", list[1].info.actorId)
        assertTrue(list[2] is ActivityEvent.ExpenseAdded)
        assertEquals(ActivityStatus.NONE, list[2].status)
        assertTrue(list[3] is ActivityEvent.SettlementRecorded)
        assertEquals(listOf(ActivityType.DELETED, ActivityType.EXPENSES, ActivityType.EXPENSES, ActivityType.PAYMENTS), list.map { it.type })
    }

    @Test
    fun build_resolvesActorGroupAndGuests() {
        val e = events(expenses = listOf(expense("a", paidBy = "guest_kenji", splitWith = "sarah"))).single()
        assertEquals("Tokyo Trip", e.info.groupName)
        assertEquals("me", e.info.actorId) // createdBy
        assertEquals("Alex", e.info.actorName)
        assertEquals("Kenji", e.info.participantNames["guest_kenji"])
        assertEquals("USD", e.currency)
    }

    @Test
    fun build_directExpenseHasNoGroup_andUnknownPeopleAreSkipped() {
        val e = events(expenses = listOf(expense("a", groupId = null, splitWith = "stranger"))).single()
        assertEquals(null, e.info.groupId)
        assertEquals(null, e.info.groupName)
        assertEquals(listOf("me", "stranger"), e.info.participantIds)
        assertEquals(setOf("me"), e.info.participantNames.keys)
    }

    @Test
    fun build_editedWithoutUpdatedAt_fallsBackToExpenseDate_andReversedStatusPlugsIn() {
        val edited = events(expenses = listOf(expense("a", timestamp = 7_000, version = 2))).single()
        assertEquals(7_000, edited.timestamp)
        val s = Settlement("s", null, "me", "sarah", usd(1), createdBy = "me")
        val reversed = buildActivityEvents(emptyList(), emptyList(), listOf(s), people, emptyList(), reversedSettlementIds = setOf("s")).single()
        assertEquals(ActivityStatus.REVERSED, reversed.status)
    }

    // ---- group activity ----

    private fun groupEvent(
        id: String, type: GroupEventType, at: Long, actor: String = "me", actorName: String = "Alex",
        subjectId: String? = null, subjectName: String? = null, details: Map<String, String> = emptyMap(), groupId: String = "g1",
    ) = GroupEvent(id, groupId, type, actor, actorName, subjectId, subjectName, details, at)

    @Test
    fun build_mergesGroupEventsByTime_asMembersEventsWithoutMoney() {
        val list = buildActivityEvents(
            listOf(expense("dinner", timestamp = 3_000)), emptyList(), emptyList(), people, listOf(tokyo),
            groupEvents = listOf(
                groupEvent("joined", GroupEventType.MEMBER_JOINED, 4_000, actor = "sarah", actorName = "Sarah", subjectId = "sarah"),
                groupEvent("g1", GroupEventType.GROUP_CREATED, 1_000),
            ),
        )
        assertEquals(listOf("joined", "dinner", "g1"), list.map { it.id })
        val joined = list[0] as ActivityEvent.GroupChanged
        assertEquals(ActivityType.MEMBERS, joined.type)
        assertEquals(null, joined.info.amount)
        assertEquals("Sarah Chen", joined.info.actorName) // the current name wins over the snapshot
        assertEquals("Tokyo Trip", joined.info.groupName)
        assertEquals(listOf("joined", "g1"), list.filtered(ActivityFilter(types = setOf(ActivityType.MEMBERS)), "").map { it.id })
        assertEquals(listOf("dinner"), list.filtered(ActivityFilter(currency = "USD"), "").map { it.id })
    }

    @Test
    fun build_groupEvents_fallBackToSnapshotNames_andRenamesAreSearchable() {
        val list = buildActivityEvents(
            emptyList(), emptyList(), emptyList(), people, listOf(tokyo),
            groupEvents = listOf(
                groupEvent("removed", GroupEventType.MEMBER_REMOVED, 2_000, subjectId = "ali", subjectName = "Ali"),
                groupEvent(
                    "renamed", GroupEventType.GROUP_UPDATED, 3_000,
                    details = mapOf(GroupEvent.OLD_NAME to "Team Office", GroupEvent.NEW_NAME to "Tokyo Trip"),
                ),
            ),
        )
        assertEquals("Ali", list.single { it.id == "removed" }.info.participantNames["ali"]) // no longer a member: snapshot
        assertEquals(listOf("removed"), list.filtered(ActivityFilter(personId = "ali"), "").map { it.id })
        assertEquals(listOf("removed"), list.filtered(ActivityFilter(), "ali").map { it.id })
        assertEquals(listOf("renamed"), list.filtered(ActivityFilter(), "team office").map { it.id })
    }

    @Test
    fun build_synthesizesGroupCreated_onlyForGroupsWithoutOne() {
        val old = tokyo.copy(createdBy = "sarah", createdAt = 500)
        val logged = lahore.copy(createdBy = "me", createdAt = 600)
        val unstamped = Group("g3", "New", memberIds = listOf("me"), createdBy = "me") // server time not back yet
        val list = buildActivityEvents(
            emptyList(), emptyList(), emptyList(), people, listOf(old, logged, unstamped),
            groupEvents = listOf(groupEvent("g2", GroupEventType.GROUP_CREATED, 700, groupId = "g2")),
        )
        assertEquals(listOf("g2", "g1"), list.map { it.id })
        val synthesized = (list[1] as ActivityEvent.GroupChanged).event
        assertEquals(GroupEventType.GROUP_CREATED, synthesized.type)
        assertEquals("g1", synthesized.groupId)
        assertEquals("sarah" to 500L, synthesized.actorId to synthesized.createdAt)
        assertEquals("Sarah Chen", list[1].info.actorName)
    }

    // ---- filters and search ----

    private val sample = events(
        expenses = listOf(
            expense("dinner", title = "Sushi Dinner", notes = "birthday", timestamp = 3_000),
            expense("rent", title = "Rent", groupId = "g2", total = pkr(5_000), paidBy = "me", splitWith = "me", timestamp = 2_000),
            expense("coffee", title = "Coffee", groupId = null, timestamp = 1_500, splitWith = "sarah"),
        ),
        deleted = listOf(expense("old", title = "Old taxi", deleted = true, version = 2, updatedAt = 900)),
        settlements = listOf(Settlement("pay", "g1", "sarah", "me", usd(300), timestamp = 1_000, createdBy = "sarah")),
    )

    private fun ids(filter: ActivityFilter = ActivityFilter(), query: String = "") = sample.filtered(filter, query).map { it.id }

    @Test
    fun filter_byType() {
        assertEquals(listOf("dinner", "rent", "coffee"), ids(ActivityFilter(types = setOf(ActivityType.EXPENSES))))
        assertEquals(listOf("pay"), ids(ActivityFilter(types = setOf(ActivityType.PAYMENTS))))
        assertEquals(listOf("old"), ids(ActivityFilter(types = setOf(ActivityType.DELETED))))
        assertEquals(setOf("pay", "old"), ids(ActivityFilter(types = setOf(ActivityType.PAYMENTS, ActivityType.DELETED))).toSet())
    }

    @Test
    fun filter_byGroupPersonCurrencyAndDates() {
        assertEquals(setOf("dinner", "pay", "old"), ids(ActivityFilter(groupId = "g1")).toSet())
        assertEquals(listOf("rent"), ids(ActivityFilter(groupId = "g2")))
        assertEquals(setOf("dinner", "coffee", "pay", "old"), ids(ActivityFilter(personId = "sarah")).toSet())
        assertEquals(listOf("rent"), ids(ActivityFilter(currency = "PKR")))
        // [1_000, 2_000): half-open, so the payment (1_000) and coffee (1_500) but not rent (2_000)
        assertEquals(listOf("coffee", "pay"), ids(ActivityFilter(fromMillis = 1_000, toMillis = 2_000)))
        assertFalse(ActivityFilter().isActive)
        assertTrue(ActivityFilter(currency = "USD").isActive)
    }

    @Test
    fun search_matchesTitleNotesGroupAndPeopleCaseInsensitively() {
        assertEquals(listOf("dinner"), ids(query = "sushi"))
        assertEquals(listOf("dinner"), ids(query = "BIRTHDAY"))
        assertEquals(listOf("rent"), ids(query = "lahore"))
        assertEquals(setOf("dinner", "coffee", "pay", "old"), ids(query = "sarah").toSet()) // people names
        assertEquals(sample.size, ids(query = "  ").size)
        assertTrue(ids(query = "zzz").isEmpty())
    }

    @Test
    fun search_combinesWithFilters() {
        assertEquals(listOf("pay"), ids(ActivityFilter(types = setOf(ActivityType.PAYMENTS)), "tokyo"))
        assertTrue(ids(ActivityFilter(groupId = "g2"), "sushi").isEmpty())
    }

    @Test
    fun globalSearch_findsGroupsPeopleAndActivity_andBlankFindsNothing() {
        val r = searchAll("sarah", listOf(tokyo, lahore), people, sample)
        assertTrue(r.groups.isEmpty())
        assertEquals(listOf("Sarah Chen"), r.people.map { it.name })
        assertTrue(r.events.isNotEmpty())
        assertEquals(listOf("Tokyo Trip"), searchAll("tokyo", listOf(tokyo, lahore), people, emptyList()).groups.map { it.name })
        assertEquals(listOf("Sarah Chen"), searchAll("sarah@", emptyList(), people, emptyList()).people.map { it.name })
        assertTrue(searchAll(" ", listOf(tokyo), people, sample).isEmpty)
        assertTrue(searchAll("nothing-here", listOf(tokyo), people, sample).isEmpty)
    }

    // ---- day grouping ----

    private fun at(zone: TimeZone, y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        Calendar.getInstance(zone).apply { clear(); set(y, m, d, h, min) }.timeInMillis

    private fun eventAt(id: String, t: Long) = ActivityEvent.ExpenseAdded(
        expense(id, timestamp = t), events(expenses = listOf(expense(id, timestamp = t))).single().info,
    )

    @Test
    fun groupByDay_usesTheGivenZone_andLabelsRelativeDays() {
        val now = at(karachi, 2026, Calendar.OCTOBER, 20, 10)
        val list = listOf(
            eventAt("late", at(karachi, 2026, Calendar.OCTOBER, 20, 23, 30)),
            eventAt("morning", at(karachi, 2026, Calendar.OCTOBER, 20, 0, 5)),
            eventAt("yday", at(karachi, 2026, Calendar.OCTOBER, 19, 23, 59)),
            eventAt("old", at(karachi, 2026, Calendar.OCTOBER, 10, 12)),
        )
        val days = groupByDay(list, now, karachi)
        assertEquals(listOf(0, 1, 10), days.map { it.daysAgo })
        assertEquals(listOf("late", "morning"), days[0].events.map { it.id })
        // The same instants fall on different days in UTC: 00:05 +05 is still the 19th there.
        val inUtc = groupByDay(list, now, utc)
        assertEquals(listOf(0, 1, 10), inUtc.map { it.daysAgo })
        assertEquals(listOf("late"), inUtc[0].events.map { it.id })
    }

    @Test
    fun localDayRange_coversWholeLocalDaysInclusive() {
        fun utcMidnight(d: Int) = at(utc, 2026, Calendar.OCTOBER, d, 0)
        val (from, to) = localDayRange(utcMidnight(18), utcMidnight(19), karachi)
        assertEquals(at(karachi, 2026, Calendar.OCTOBER, 18, 0), from)
        assertEquals(at(karachi, 2026, Calendar.OCTOBER, 20, 0), to)
        val (a, b) = localDayRange(utcMidnight(18), utcMidnight(18), karachi) // single day
        assertEquals(b - a, 24 * 3_600_000L)
    }

    // ---- paging ----

    @Test
    fun pageWindow_growsByPages_andNeverShrinksBelowOne() {
        val items = (1..120).toList()
        assertEquals(50, items.pageWindow(1).size)
        assertEquals(100, items.pageWindow(2).size)
        assertEquals(120, items.pageWindow(3).size)
        assertEquals(50, items.pageWindow(0).size)
        assertEquals(items.take(5), items.pageWindow(1, pageSize = 5))
    }

    // ---- fake repository: deleted expenses ----

    @Test
    fun fake_deletedExpenses_trackDeleteAndRestore_andStayOutOfExpenses() = runBlocking<Unit> {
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
