package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.ExpenseRevision
import com.example.splitwise.data.model.RevisionKind
import com.example.splitwise.data.model.SplitMethodKind
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun deletedUserKeepsNameMarkedDeleted() {
        assertEquals("Ada (deleted)", UserDto.fromMap("doc", mapOf("name" to "Ada", "deleted" to true))?.name)
        assertEquals("Ada", UserDto.fromMap("doc", mapOf("name" to "Ada", "deleted" to false))?.name)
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
                "category", "timestamp", "notes", "createdBy", "createdAt", "schemaVersion",
                "splitMethod", "splitInputs", "version", "deleted"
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
                "timestamp", "createdBy", "createdAt", "schemaVersion", "note" // M6: note always written
            ),
            SettlementDto.toMap(settlement).keys
        )
    }

    // --- groups ---

    private val group = Group(id = "g1", name = "Trip", category = GroupCategory.TRIP, currency = Currencies.PKR, memberIds = listOf("u1", "u2"), createdBy = "u1")

    @Test
    fun groupRoundTrip() {
        assertEquals(group, GroupDto.fromMap("g1", GroupDto.toMap(group)))
        // joinToken is never written on create; read when a link exists.
        assertEquals(group.copy(joinToken = "tok"), GroupDto.fromMap("g1", GroupDto.toMap(group) + ("joinToken" to "tok")))
        // createdAt: the server time once stamped (a pending server timestamp reads as null).
        assertEquals(group.copy(createdAt = 1_700_000_000_000), GroupDto.fromMap("g1", GroupDto.toMap(group) + ("createdAt" to Timestamp(1_700_000_000, 0))))
    }

    // --- group activity ---

    @Test
    fun groupEventRoundTrip_writesOptionalFieldsOnlyWhenSet_andSkipsUnknownTypes() {
        val event = GroupEvent(
            "e1", "g1", GroupEventType.MEMBER_REMOVED, "u1", "Ada", subjectId = "guest_1", subjectName = "Sam", createdAt = 1_700_000_000_000,
        )
        val written = GroupEventDto.toMap(event)
        assertEquals(FieldValue.serverTimestamp(), written["createdAt"])
        val stored = written + ("createdAt" to Timestamp(1_700_000_000, 0))
        assertEquals(event, GroupEventDto.fromMap("g1", "e1", stored))

        val left = event.copy(type = GroupEventType.MEMBER_LEFT, subjectId = null, subjectName = null, details = mapOf(GroupEvent.VIA to "LINK"))
        assertEquals(
            setOf("type", "actorId", "actorName", "details", "createdAt", "schemaVersion"),
            GroupEventDto.toMap(left).keys,
        )
        assertNull(GroupEventDto.fromMap("g1", "e1", stored + ("type" to "GROUP_ARCHIVED")))
        assertNull(GroupEventDto.fromMap("g1", "e1", stored - "schemaVersion"))
        assertNull(GroupEventDto.fromMap("g1", "e1", stored - "createdAt"))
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
    fun groupCustomCategoryRoundTrips_blankBecomesOther() {
        val party = GroupDto.fromMap("g1", GroupDto.toMap(group) + ("category" to "Office Party"))?.category
        assertEquals("Office Party", party?.displayName)
        assertEquals("Office Party", GroupDto.toMap(group.copy(category = party!!))["category"])
        assertEquals(GroupCategory.OTHER, GroupDto.fromMap("g1", GroupDto.toMap(group) + ("category" to " "))?.category)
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
    fun expenseCustomCategoryRoundTrips_blankBecomesOther() {
        val chai = expense.copy(category = ExpenseCategory.of("Office chai")!!)
        assertEquals("Office chai", ExpenseDto.toMap(chai)["category"])
        assertEquals(chai, ExpenseDto.fromMap("e1", ExpenseDto.toMap(chai)))
        assertEquals("FOOD_AND_DRINKS", ExpenseDto.toMap(expense)["category"])
        assertEquals(ExpenseCategory.OTHER, ExpenseDto.fromMap("e1", ExpenseDto.toMap(expense) + ("category" to " "))?.category)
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
        assertNull(ExpenseDto.fromMap("e1", valid - "createdBy"))
        assertNull(ExpenseDto.fromMap("other", valid))
        assertNull("float split input", ExpenseDto.fromMap("e1", valid + ("splitInputs" to mapOf("u1" to 1.5))))
        assertNull("deleted not a bool", ExpenseDto.fromMap("e1", valid + ("deleted" to "yes")))
    }

    @Test
    fun editedExpenseWithoutCreatorInSplitIsStillReadable() {
        // M5: the group owner may edit the creator out of the split; the expense must not vanish.
        val edited = expense.copy(createdBy = "u9")
        assertEquals(edited, ExpenseDto.fromMap("e1", ExpenseDto.toMap(edited)))
    }

    @Test
    fun expenseCreateWritesM5FieldsAtVersionOne() {
        val e = ExpenseDto.toMap(expense.copy(splitMethod = SplitMethodKind.SHARES, splitInputs = mapOf("u1" to 2L, "u2" to 1L), version = 7))
        assertEquals("SHARES", e["splitMethod"])
        assertEquals(mapOf("u1" to 2L, "u2" to 1L), e["splitInputs"])
        assertEquals(1L, e["version"])
        assertEquals(false, e["deleted"])
    }

    @Test
    fun preM5ExpenseReadsWithDefaults() {
        val preM5 = ExpenseDto.toMap(expense) - setOf("splitMethod", "splitInputs", "version", "deleted")
        val read = ExpenseDto.fromMap("e1", preM5)!!
        assertEquals(expense, read)
        assertEquals(1, read.version)
        assertEquals(false, read.deleted)
        assertEquals(SplitMethodKind.EQUAL, read.splitMethod)
        assertEquals(emptyMap<String, Long>(), read.splitInputs)
        assertEquals("", read.updatedBy)
        assertNull(read.updatedAt)
    }

    @Test
    fun editedExpenseReadsVersionDeletedAndUpdater() {
        val stored = ExpenseDto.toMap(expense) + mapOf(
            "version" to 3L, "deleted" to true, "updatedBy" to "u2", "updatedAt" to Timestamp(1_700_000_000, 0),
            "splitMethod" to "EXACT", "splitInputs" to mapOf("u1" to 1_501L, "u2" to 1_500L)
        )
        assertEquals(
            expense.copy(
                version = 3, deleted = true, updatedBy = "u2", updatedAt = 1_700_000_000_000L,
                splitMethod = SplitMethodKind.EXACT, splitInputs = mapOf("u1" to 1_501L, "u2" to 1_500L)
            ),
            ExpenseDto.fromMap("e1", stored)
        )
    }

    @Test
    fun editAndDeleteMapsStampVersionAndEditor() {
        val after = expense.copy(title = "Lunch", version = 2)
        val edit = ExpenseDto.editMap(after, "u2")
        assertEquals(
            setOf(
                "title", "totalMinor", "paidById", "splits", "participantIds", "category", "timestamp", "notes",
                "splitMethod", "splitInputs", "version", "updatedBy", "updatedAt"
            ),
            edit.keys
        )
        assertEquals(2L, edit["version"])
        assertEquals("u2", edit["updatedBy"])
        assertEquals(FieldValue.serverTimestamp(), edit["updatedAt"])
        assertEquals(
            mapOf("deleted" to true, "version" to 4L, "updatedBy" to "u1", "updatedAt" to FieldValue.serverTimestamp()),
            ExpenseDto.deletedMap(true, 4, "u1")
        )
    }

    @Test
    fun revisionRoundTripKeepsBeforeWithParentIdentity() {
        val before = expense.copy(splitMethod = SplitMethodKind.EXACT, splitInputs = mapOf("u1" to 1_501L, "u2" to 1_500L))
        val map = ExpenseRevisionDto.toMap(before, 2, RevisionKind.EDITED, "u2", "Wrong total")
        assertEquals(
            setOf("expenseId", "version", "kind", "editedBy", "editedAt", "reason", "before", "schemaVersion"),
            map.keys
        )
        assertEquals(2L, map["version"])
        assertEquals(FieldValue.serverTimestamp(), map["editedAt"])
        @Suppress("UNCHECKED_CAST")
        assertEquals(
            setOf(
                "title", "totalMinor", "currency", "paidById", "splits", "category", "timestamp", "notes",
                "splitMethod", "splitInputs", "deleted"
            ),
            (map["before"] as Map<String, Any?>).keys
        )

        val parent = expense.copy(title = "Lunch", version = 2)
        val stored = map + ("editedAt" to Timestamp(1_700_000_000, 0))
        assertEquals(
            ExpenseRevision("e1", 2, RevisionKind.EDITED, "u2", 1_700_000_000_000L, "Wrong total", before),
            ExpenseRevisionDto.fromMap(stored, parent)
        )
        assertNull("other expense", ExpenseRevisionDto.fromMap(map, parent.copy(id = "e2")))
        assertNull("unknown kind", ExpenseRevisionDto.fromMap(map + ("kind" to "PURGED"), parent))
        assertNull("no before", ExpenseRevisionDto.fromMap(map - "before", parent))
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

    // --- settlements, M6: note + linked reversal ---

    @Test
    fun settlementM6_noteAndReversalRoundTrip_exactFields() {
        val withNote = settlement.copy(note = "Cash at lunch")
        val map = SettlementDto.toMap(withNote)
        assertEquals("Cash at lunch", map["note"])
        assertFalse("plain payments carry no reversal fields", map.containsKey("reversalOf") || map.containsKey("reason"))
        assertEquals(withNote, SettlementDto.fromMap("s1", map))

        val reversal = Settlement("reversal__s1", null, "u2", "u1", usd(1_250), 4L, "u1", reversalOf = "s1", reason = "Wrong person")
        val reversalMap = SettlementDto.toMap(reversal)
        assertEquals("s1", reversalMap["reversalOf"])
        assertEquals("Wrong person", reversalMap["reason"])
        assertEquals("", reversalMap["note"])
        assertEquals(reversal, SettlementDto.fromMap("reversal__s1", reversalMap))
    }

    @Test
    fun settlementM6_preM6DocReadsWithDefaults_badReversalsAreNull() {
        val preM6 = SettlementDto.toMap(settlement) - "note"
        assertEquals(settlement.copy(note = ""), SettlementDto.fromMap("s1", preM6))
        val valid = SettlementDto.toMap(settlement)
        assertNull("note too long", SettlementDto.fromMap("s1", valid + ("note" to "x".repeat(501))))
        assertNull("reason without reversalOf", SettlementDto.fromMap("s1", valid + ("reason" to "why")))
        assertNull("reversal id doesn't match", SettlementDto.fromMap("s1", valid + mapOf("reversalOf" to "s0", "reason" to "why")))
        assertNull(
            "reversal without reason",
            SettlementDto.fromMap("reversal__s0", valid + mapOf("id" to "reversal__s0", "reversalOf" to "s0")),
        )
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
