package com.example.splitwise.data.firebase.dto

import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.data.model.Split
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

    // --- groups ---

    @Test
    fun groupRoundTrip() {
        val group = Group(id = "g1", name = "Trip", category = GroupCategory.TRIP, memberIds = listOf("u1", "u2"), createdAt = 5L)
        assertEquals(group, GroupDto.fromMap("g1", GroupDto.toMap(group)))
    }

    @Test
    fun groupUnknownCategoryBecomesOther() {
        val group = GroupDto.fromMap("g1", mapOf("name" to "G", "category" to "PARTY", "createdAt" to 1L))
        assertEquals(GroupCategory.OTHER, group?.category)
    }

    @Test
    fun malformedGroupIsNull() {
        assertNull(GroupDto.fromMap("g1", mapOf("category" to "TRIP")))
        assertNull(GroupDto.fromMap("g1", mapOf("name" to "G", "createdAt" to "yesterday")))
    }

    // --- expenses ---

    private val expense = Expense(
        id = "e1",
        groupId = "g1",
        title = "Dinner",
        totalAmount = 30.0,
        paidById = "u1",
        splits = listOf(Split("u1", 15.0), Split("u2", 15.0)),
        category = ExpenseCategory.FOOD_AND_DRINKS,
        timestamp = 9L,
        notes = "n"
    )

    @Test
    fun expenseRoundTrip() {
        assertEquals(expense, ExpenseDto.fromMap("e1", ExpenseDto.toMap(expense)))
    }

    @Test
    fun expenseWritesParticipantsAndBlankGroupForDirect() {
        val map = ExpenseDto.toMap(expense.copy(groupId = null, paidById = "u3"))
        assertEquals(listOf("u1", "u2", "u3"), map["participantIds"])
        assertEquals("", map["groupId"])
        // v1 quirk kept: a direct expense reads back with groupId "" rather than null.
        assertEquals("", ExpenseDto.fromMap("e1", map)?.groupId)
    }

    @Test
    fun expenseNumbersAcceptAnyNumericType() {
        val map = ExpenseDto.toMap(expense).toMutableMap()
        map["totalAmount"] = 30L
        map["splits"] = listOf(mapOf("memberId" to "u1", "amount" to 30L), mapOf("amount" to 1.0))
        val read = ExpenseDto.fromMap("e1", map)
        assertEquals(30.0, read!!.totalAmount, 0.0)
        assertEquals(listOf(Split("u1", 30.0)), read.splits) // split without memberId dropped
    }

    @Test
    fun malformedExpenseIsNull() {
        val valid = ExpenseDto.toMap(expense)
        assertNull(ExpenseDto.fromMap("e1", valid - "title"))
        assertNull(ExpenseDto.fromMap("e1", valid - "paidById"))
        assertNull(ExpenseDto.fromMap("e1", valid + ("totalAmount" to "30")))
        assertNull(ExpenseDto.fromMap("e1", valid + ("splits" to listOf("not a map"))))
    }

    // --- settlements ---

    private val settlement = Settlement(id = "s1", groupId = "g1", fromMemberId = "u1", toMemberId = "u2", amount = 12.5, timestamp = 3L)

    @Test
    fun settlementRoundTrip() {
        assertEquals(settlement, SettlementDto.fromMap("s1", SettlementDto.toMap(settlement)))
        assertEquals(listOf("u1", "u2"), SettlementDto.toMap(settlement)["participantIds"])
    }

    @Test
    fun malformedSettlementIsNull() {
        val valid = SettlementDto.toMap(settlement)
        assertNull(SettlementDto.fromMap("s1", valid - "fromMemberId"))
        assertNull(SettlementDto.fromMap("s1", valid - "toMemberId"))
        assertNull(SettlementDto.fromMap("s1", valid + ("timestamp" to "today")))
    }
}
