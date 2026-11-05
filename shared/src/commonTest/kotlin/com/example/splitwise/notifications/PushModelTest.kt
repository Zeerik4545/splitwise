package com.example.splitwise.notifications

import androidx.compose.runtime.mutableIntStateOf
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.Activity
import com.example.splitwise.ExpenseDetail
import com.example.splitwise.GroupDetail
import com.example.splitwise.GroupsAndPeople
import com.example.splitwise.Overview
import com.example.splitwise.PersonDetail
import com.example.splitwise.SettlementDetail
import com.example.splitwise.data.sync.QueuedWrite
import com.example.splitwise.ui.main.ShellNavState
import com.example.splitwise.ui.main.TopLevelTab
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class PushModelTest {

    /** What the relay sends for a group expense (relay/src/index.js expenseMessage). */
    private val expenseAdded = mapOf(
        "kind" to "expense_added", "recipient" to "bob", "expenseId" to "e1", "groupId" to "trip", "groupName" to "Weekend Trip",
        "title" to "Weekend Trip", "body" to "Alice added \"Dinner\" (\$90.00). You owe \$30.00.", "publicBody" to "New expense in Weekend Trip",
    )

    @Test
    fun expense_isOnTheExpensesChannel_bundledByGroup_privateOnTheLockScreen_andOpensTheExpense() {
        assertEquals(
            PushMessage(
                channel = PushChannel.EXPENSES,
                title = "Weekend Trip",
                body = "Alice added \"Dinner\" (\$90.00). You owe \$30.00.",
                publicBody = "New expense in Weekend Trip",
                bundle = "trip",
                bundleTitle = "Weekend Trip",
                tag = "expense:e1",
                link = "expense/e1",
            ),
            PushMessage.parse(expenseAdded, signedInUid = "bob"),
        )
    }

    @Test
    fun laterPushesAboutTheSameExpense_replaceIt_andADeletedOneOpensItsGroupOrActivity() {
        val edited = PushMessage.parse(expenseAdded + ("kind" to "expense_edited"), "bob")!!
        val deleted = PushMessage.parse(expenseAdded + ("kind" to "expense_deleted"), "bob")!!
        assertEquals("expense:e1", edited.tag)
        assertEquals("expense:e1", deleted.tag)
        assertEquals("expense/e1", edited.link)
        assertEquals("group/trip", deleted.link)
        val direct = PushMessage.parse(expenseAdded - "groupId" - "groupName" + ("kind" to "expense_deleted"), "bob")!!
        assertEquals(DeepLinks.ACTIVITY, direct.link)
        assertEquals(PushMessage.DIRECT, direct.bundle)
        assertNull(direct.bundleTitle)
    }

    @Test
    fun eachKind_getsItsChannelAndLink() {
        fun parse(kind: String, vararg ids: Pair<String, String>) =
            PushMessage.parse(mapOf("kind" to kind, "recipient" to "me", "title" to "t", "body" to "b") + ids, "me")!!

        parse("payment_added", "settlementId" to "s1").run {
            assertEquals(PushChannel.PAYMENTS, channel)
            assertEquals("payment/s1", link)
            assertEquals(PushMessage.DIRECT, bundle)
            assertEquals("t", publicBody) // no lock-screen text sent: the title stands in
        }
        assertEquals("payment/reversal__s1", parse("payment_reversed", "settlementId" to "reversal__s1").link)
        parse("added_to_group", "groupId" to "g1").run {
            assertEquals(PushChannel.GROUPS, channel)
            assertEquals("group/g1", link)
            assertEquals("g1", bundle)
        }
        parse("group_invite", "groupId" to "g1").run {
            assertEquals(PushChannel.GROUPS, channel)
            assertEquals(DeepLinks.PEOPLE, link)
        }
        parse("friend_added", "personId" to "alice").run {
            assertEquals(PushChannel.GROUPS, channel)
            assertEquals("person/alice", link)
            assertEquals(PushMessage.PEOPLE, bundle)
        }
        assertEquals(DeepLinks.PEOPLE, parse("friend_invite", "personId" to "alice").link)
    }

    @Test
    fun aPushForSomeoneElse_anUnknownKind_orAMissingId_isDropped() {
        assertNull(PushMessage.parse(expenseAdded, signedInUid = null), "signed out since")
        assertNull(PushMessage.parse(expenseAdded, signedInUid = "carol"), "another account on this phone")
        assertNull(PushMessage.parse(expenseAdded + ("kind" to "lottery_won"), "bob"))
        assertNull(PushMessage.parse(expenseAdded - "expenseId", "bob"))
        assertNull(PushMessage.parse(expenseAdded - "body", "bob"))
    }

    @Test
    fun deepLinks_roundTripToTheirScreens_andAnythingElseIsNull() {
        assertEquals(ExpenseDetail("e1"), DeepLinks.parse(DeepLinks.expense("e1")))
        assertEquals(SettlementDetail("reversal__s1"), DeepLinks.parse(DeepLinks.payment("reversal__s1")))
        assertEquals(GroupDetail("g1"), DeepLinks.parse(DeepLinks.group("g1")))
        assertEquals(PersonDetail("p1"), DeepLinks.parse(DeepLinks.person("p1")))
        assertEquals(Activity, DeepLinks.parse(DeepLinks.ACTIVITY))
        assertEquals(GroupsAndPeople, DeepLinks.parse(DeepLinks.PEOPLE))
        for (bad in listOf(null, "", "expense", "expense/", "expense/a/b", "settings/x", "https://evil.example/expense/e1")) {
            assertNull(DeepLinks.parse(bad), bad)
        }
    }

    @Test
    fun open_putsGroupsAndPeopleOnTheirTab_andExpensesAndPaymentsOverActivity() {
        val nav = ShellNavState(mutableIntStateOf(0), TopLevelTab.entries.map { mutableListOf<NavKey>(it.root) })

        nav.open(ExpenseDetail("e1"))
        assertEquals(TopLevelTab.ACTIVITY, nav.selectedTab)
        assertEquals(listOf(Activity, ExpenseDetail("e1")), nav.currentStack)
        nav.open(ExpenseDetail("e1")) // the same tap twice doesn't stack it twice
        assertEquals(listOf(Activity, ExpenseDetail("e1")), nav.currentStack)

        nav.open(GroupDetail("g1"))
        assertEquals(TopLevelTab.GROUPS_AND_PEOPLE, nav.selectedTab)
        assertEquals(listOf(GroupsAndPeople, GroupDetail("g1")), nav.currentStack)

        nav.open(GroupsAndPeople) // invitations: the tab's root
        assertEquals(listOf(GroupsAndPeople), nav.currentStack)
        assertEquals<List<NavKey>>(listOf(Overview), nav.stacks[TopLevelTab.OVERVIEW.ordinal])
    }

    @Test
    fun relayEvents_sayWhatHappenedAndToWhich_neverWhoOrWhat() {
        assertEquals(RelayEvent("expense_added", mapOf("expenseId" to "e1")), RelayEvent.confirmed(QueuedWrite(QueuedWrite.Kind.EXPENSE, "e1", "Dinner")))
        assertEquals(RelayEvent("payment_added", mapOf("settlementId" to "s1")), RelayEvent.confirmed(QueuedWrite(QueuedWrite.Kind.SETTLEMENT, "s1")))
        assertEquals(RelayEvent("group_created", mapOf("groupId" to "g1")), RelayEvent.confirmed(QueuedWrite(QueuedWrite.Kind.GROUP, "g1", "Trip")))
        assertEquals(
            RelayEvent("invitation_sent", mapOf("invitationId" to "g1__a@b.c")),
            RelayEvent.confirmed(QueuedWrite(QueuedWrite.Kind.INVITATION, "g1__a@b.c", "a@b.c")),
        )
        assertEquals(RelayEvent("friend_added", mapOf("friendId" to "u2")), RelayEvent.confirmed(QueuedWrite(QueuedWrite.Kind.FRIEND, "u2", "Ali")))
        assertEquals(RelayEvent("member_added", mapOf("groupId" to "g1", "memberId" to "u2")), RelayEvent.memberAdded("g1", "u2"))
    }
}
