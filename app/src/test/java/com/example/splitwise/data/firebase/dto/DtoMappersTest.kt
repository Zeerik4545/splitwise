package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DtoMappersTest {

    // --- users ---

    private val member = Member(id = "u1", name = "Ada", email = "ada@x.io", avatarColorHex = 0xFF4CAF50, friendIds = listOf("u2"))

    @Test
    fun userRoundTrip() {
        assertEquals(member, UserDto.fromMap("u1", UserDto.toMap(member)))
    }

    @Test
    fun userOptionalFieldsOnlyWhenGiven() {
        assertEquals(setOf("id", "name", "email", "avatarColorHex", "friendIds"), UserDto.toMap(member).keys)
        assertEquals(1L, UserDto.toMap(member, createdAt = 1L)["createdAt"])
        assertEquals("", UserDto.toMap(member, creatorId = "")["creatorId"])
    }

    @Test
    fun userDefaultsAndDocIdFallback() {
        assertEquals(
            Member(id = "doc", name = "Ada", email = "", avatarColorHex = 0xFF1CC29F, friendIds = emptyList()),
            UserDto.fromMap("doc", mapOf("name" to "Ada"))
        )
    }

    @Test
    fun malformedUserIsNull() {
        assertNull(UserDto.fromMap("doc", mapOf("email" to "a@b.c")))           // no name
        assertNull(UserDto.fromMap("doc", mapOf("name" to 42L)))                 // wrong type
        assertNull(UserDto.fromMap("doc", mapOf("name" to "A", "id" to 7L)))     // wrong id type, no silent fallback
        assertNull(UserDto.fromMap("doc", mapOf("name" to "A", "avatarColorHex" to "red")))
    }

    @Test
    fun mergeProfileOverlaysStoredFields() {
        val fallback = Member(id = "u1", name = "Fallback", email = "f@x.io", avatarColorHex = 1L, isCurrentUser = true)
        val merged = UserDto.mergeProfile(fallback, mapOf("name" to "Stored", "friendIds" to listOf("u2")))
        assertEquals(fallback.copy(name = "Stored", friendIds = listOf("u2")), merged)
    }

    @Test(expected = IllegalArgumentException::class)
    fun mergeProfileThrowsOnWrongType() {
        UserDto.mergeProfile(member, mapOf("name" to 1L))
    }

    // --- schema v2 ---

    private val usd = { minor: Long -> Money(minor, Currencies.USD) }

    @Test
    fun v2WritesExactSchemaFieldsWithIntegerMoneyAndServerTimestamp() {
        assertEquals(
            setOf("id", "name", "category", "currency", "memberIds", "guests", "createdBy", "createdAt", "schemaVersion"),
            GroupDto.toMap(group).keys
        )
        val e = ExpenseDto.toMap(expense)
        assertEquals(
            setOf(
                "id", "groupId", "title", "currency", "totalMinor", "paidById", "splits", "participantIds",
                "category", "timestamp", "notes", "createdBy", "createdAt", "schemaVersion"
            ),
            e.keys
        )
        assertEquals(3_001L, e["totalMinor"])
        assertEquals("EUR", e["currency"])
        assertEquals(listOf(mapOf("memberId" to "u1", "amountMinor" to 1_501L), mapOf("memberId" to "u2", "amountMinor" to 1_500L)), e["splits"])
        assertEquals(2L, e["schemaVersion"])
        assertEquals(FieldValue.serverTimestamp(), e["createdAt"])
        assertEquals(
            setOf(
                "id", "groupId", "currency", "amountMinor", "fromMemberId", "toMemberId", "participantIds",
                "timestamp", "createdBy", "createdAt", "schemaVersion"
            ),
            SettlementDto.toMap(settlement).keys
        )
    }

    // --- groups ---

    private val group = Group(id = "g1", name = "Trip", category = GroupCategory.TRIP, currency = Currencies.PKR, memberIds = listOf("u1", "u2"), createdBy = "u1")

    @Test
    fun groupRoundTrip() {
        assertEquals(group, GroupDto.fromMap("g1", GroupDto.toMap(group)))
    }

    @Test
    fun groupGuestsRoundTripAndMissingGuestsIsEmpty() {
        val withGuests = group.copy(guests = listOf(Guest("guest_1", "Sam"), Guest("guest_2", "Kai")))
        val map = GroupDto.toMap(withGuests)
        assertEquals(listOf(mapOf("id" to "guest_1", "name" to "Sam"), mapOf("id" to "guest_2", "name" to "Kai")), map["guests"])
        assertEquals(withGuests, GroupDto.fromMap("g1", map))
        assertEquals(group, GroupDto.fromMap("g1", GroupDto.toMap(group) - "guests"))
    }

    @Test
    fun malformedGuestsMakeTheGroupNull() {
        val valid = GroupDto.toMap(group)
        assertNull(GroupDto.fromMap("g1", valid + ("guests" to "Sam")))
        assertNull(GroupDto.fromMap("g1", valid + ("guests" to listOf("Sam"))))
        assertNull(GroupDto.fromMap("g1", valid + ("guests" to listOf(mapOf("id" to "guest_1")))))
        assertNull("guest id needs the prefix", GroupDto.fromMap("g1", valid + ("guests" to listOf(mapOf("id" to "u2", "name" to "Sam")))))
    }

    @Test
    fun groupUnknownCategoryBecomesOther() {
        val map = GroupDto.toMap(group) + ("category" to "PARTY")
        assertEquals(GroupCategory.OTHER, GroupDto.fromMap("g1", map)?.category)
    }

    @Test
    fun legacyOrMalformedGroupIsNull() {
        val valid = GroupDto.toMap(group)
        assertNull("v1: no schemaVersion", GroupDto.fromMap("g1", mapOf("id" to "g1", "name" to "G", "memberIds" to listOf("u1"))))
        assertNull(GroupDto.fromMap("g1", valid + ("schemaVersion" to 1L)))
        assertNull(GroupDto.fromMap("g1", valid + ("schemaVersion" to 2.0)))
        assertNull(GroupDto.fromMap("g1", valid - "name"))
        assertNull(GroupDto.fromMap("g1", valid + ("currency" to "JPY")))
        assertNull(GroupDto.fromMap("g1", valid - "currency"))
        assertNull(GroupDto.fromMap("g1", valid - "createdBy"))
        assertNull("creator must be a member", GroupDto.fromMap("g1", valid + ("createdBy" to "u9")))
        assertNull("id must match the document", GroupDto.fromMap("other", valid))
    }

    // --- expenses ---

    private val expense = Expense(
        id = "e1",
        groupId = "g1",
        title = "Dinner",
        total = Money(3_001, Currencies.EUR),
        paidById = "u1",
        splits = listOf(Split("u1", Money(1_501, Currencies.EUR)), Split("u2", Money(1_500, Currencies.EUR))),
        category = ExpenseCategory.FOOD_AND_DRINKS,
        timestamp = 9L,
        notes = "n",
        createdBy = "u1"
    )

    @Test
    fun expenseRoundTrip() {
        assertEquals(expense, ExpenseDto.fromMap("e1", ExpenseDto.toMap(expense)))
    }

    @Test
    fun expenseWritesParticipantsAndBlankGroupForDirect() {
        val direct = expense.copy(groupId = null, paidById = "u3", createdBy = "u3")
        val map = ExpenseDto.toMap(direct)
        assertEquals(listOf("u3", "u1", "u2"), map["participantIds"])
        assertEquals("", map["groupId"])
        assertEquals(direct, ExpenseDto.fromMap("e1", map))
    }

    @Test
    fun legacyOrMalformedExpenseIsNull() {
        val valid = ExpenseDto.toMap(expense)
        val v1 = mapOf(
            "id" to "e1", "groupId" to "", "title" to "Dinner", "totalAmount" to 30.0, "paidById" to "u1",
            "splits" to listOf(mapOf("memberId" to "u1", "amount" to 30.0)), "participantIds" to listOf("u1"),
            "category" to "OTHER", "timestamp" to 1L, "notes" to ""
        )
        assertNull("v1 document", ExpenseDto.fromMap("e1", v1))
        assertNull(ExpenseDto.fromMap("e1", valid - "schemaVersion"))
        assertNull(ExpenseDto.fromMap("e1", valid - "title"))
        assertNull(ExpenseDto.fromMap("e1", valid - "paidById"))
        assertNull("unsupported currency", ExpenseDto.fromMap("e1", valid + ("currency" to "JPY")))
        assertNull("float total", ExpenseDto.fromMap("e1", valid + ("totalMinor" to 3_001.0)))
        assertNull("string total", ExpenseDto.fromMap("e1", valid + ("totalMinor" to "3001")))
        assertNull(
            "float split",
            ExpenseDto.fromMap("e1", valid + ("splits" to listOf(mapOf("memberId" to "u1", "amountMinor" to 3_001.0))))
        )
        assertNull(
            "splits don't sum to total",
            ExpenseDto.fromMap("e1", valid + ("splits" to listOf(mapOf("memberId" to "u1", "amountMinor" to 3_000L))))
        )
        assertNull("split not a map", ExpenseDto.fromMap("e1", valid + ("splits" to listOf("not a map"))))
        assertNull("creator not a participant", ExpenseDto.fromMap("e1", valid + ("createdBy" to "u9")))
        assertNull(ExpenseDto.fromMap("e1", valid - "createdBy"))
        assertNull(ExpenseDto.fromMap("other", valid))
    }

    // --- settlements ---

    private val settlement = Settlement(id = "s1", groupId = null, fromMemberId = "u1", toMemberId = "u2", amount = usd(1_250), timestamp = 3L, createdBy = "u2")

    @Test
    fun settlementRoundTrip() {
        assertEquals(settlement, SettlementDto.fromMap("s1", SettlementDto.toMap(settlement)))
        assertEquals(listOf("u1", "u2"), SettlementDto.toMap(settlement)["participantIds"])
        assertEquals("", SettlementDto.toMap(settlement)["groupId"])
        assertEquals(1_250L, SettlementDto.toMap(settlement)["amountMinor"])
    }

    @Test
    fun legacyOrMalformedSettlementIsNull() {
        val valid = SettlementDto.toMap(settlement)
        val v1 = mapOf("id" to "s1", "groupId" to "", "fromMemberId" to "u1", "toMemberId" to "u2", "amount" to 12.5, "timestamp" to 3L)
        assertNull("v1 document", SettlementDto.fromMap("s1", v1))
        assertNull(SettlementDto.fromMap("s1", valid - "fromMemberId"))
        assertNull(SettlementDto.fromMap("s1", valid - "toMemberId"))
        assertNull(SettlementDto.fromMap("s1", valid + ("timestamp" to "today")))
        assertNull(SettlementDto.fromMap("s1", valid + ("amountMinor" to 12.5)))
        assertNull(SettlementDto.fromMap("s1", valid + ("amountMinor" to 0L)))
        assertNull(SettlementDto.fromMap("s1", valid + ("currency" to "XYZ")))
        assertNull(SettlementDto.fromMap("s1", valid + ("toMemberId" to "u1")))
        assertNull(SettlementDto.fromMap("s1", valid + ("createdBy" to "u9")))
    }

    // --- invitations ---

    private val groupInvite = Invitation(
        id = "g1__bea@x.io", email = "bea@x.io", groupId = "g1", groupName = "Trip",
        invitedBy = "u1", inviterName = "Al", status = InvitationStatus.PENDING
    )
    private val friendInvite = Invitation(
        id = "friend__u1__cy@x.io", email = "cy@x.io", groupId = null, groupName = "",
        invitedBy = "u1", inviterName = "Al", status = InvitationStatus.DECLINED
    )

    @Test
    fun invitationRoundTripWithExactSchemaFields() {
        val map = InvitationDto.toMap(groupInvite)
        assertEquals(
            setOf("id", "email", "groupId", "groupName", "invitedBy", "inviterName", "status", "createdAt", "schemaVersion"),
            map.keys
        )
        assertEquals("PENDING", map["status"])
        assertEquals(2L, map["schemaVersion"])
        assertEquals(FieldValue.serverTimestamp(), map["createdAt"])
        assertEquals(groupInvite, InvitationDto.fromMap(groupInvite.id, map))

        val friendMap = InvitationDto.toMap(friendInvite)
        assertEquals("", friendMap["groupId"])
        assertEquals(friendInvite, InvitationDto.fromMap(friendInvite.id, friendMap))
        assertEquals(mapOf("status" to "ACCEPTED"), InvitationDto.statusUpdate(InvitationStatus.ACCEPTED))
    }

    @Test
    fun legacyOrMalformedInvitationIsNull() {
        val valid = InvitationDto.toMap(groupInvite)
        assertNull("no schemaVersion", InvitationDto.fromMap(groupInvite.id, valid - "schemaVersion"))
        assertNull(InvitationDto.fromMap(groupInvite.id, valid - "email"))
        assertNull(InvitationDto.fromMap(groupInvite.id, valid - "invitedBy"))
        assertNull("unknown status", InvitationDto.fromMap(groupInvite.id, valid + ("status" to "EXPIRED")))
        assertNull("id must match the document", InvitationDto.fromMap("other", valid))
        assertNull("id must match group + email", InvitationDto.fromMap(groupInvite.id, valid + ("groupId" to "g2")))
        assertNull("email must be lowercased", InvitationDto.fromMap("g1__Bea@x.io", valid + mapOf("id" to "g1__Bea@x.io", "email" to "Bea@x.io")))
        assertNull(InvitationDto.fromMap(groupInvite.id, valid + ("inviterName" to 7L)))
    }
}
