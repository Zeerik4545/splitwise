package com.example.splitwise.data.firebase

import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.InvitationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ListenerHelpersTest {

    private data class Item(val id: String, val rank: Int)

    @Test
    fun mergedResults_dedupesByIdAcrossListenersAndSorts() {
        val merged = MergedResults(Item::id, compareBy { it.rank })
        merged.put("mine", listOf(Item("e1", 2), Item("e2", 1)))
        merged.put("group/g1", listOf(Item("e2", 1), Item("e3", 0)))
        assertEquals(listOf("e3", "e2", "e1"), merged.items.value.map { it.id })

        // Leaving g1 drops only what g1 contributed; e2 stays through "mine".
        merged.remove("group/g1")
        assertEquals(listOf("e2", "e1"), merged.items.value.map { it.id })

        merged.put("mine", emptyList())
        assertEquals(emptyList<Item>(), merged.items.value)
        merged.put("group/g2", listOf(Item("e4", 0)))
        merged.clear()
        assertEquals(emptyList<Item>(), merged.items.value)
    }

    @Test
    fun mergedResults_dropsItemsTheFilterRejects() {
        // Soft-deleted expenses: hidden after merging, back when the listener reports them restored.
        val merged = MergedResults(Item::id, compareBy { it.rank }, keep = { it.rank >= 0 })
        merged.put("mine", listOf(Item("e1", 1), Item("e2", -1)))
        merged.put("group/g1", listOf(Item("e2", -1)))
        assertEquals(listOf("e1"), merged.items.value.map { it.id })
        merged.put("mine", listOf(Item("e1", 1), Item("e2", 0)))
        merged.put("group/g1", listOf(Item("e2", 0)))
        assertEquals(listOf("e2", "e1"), merged.items.value.map { it.id })
    }

    @Test
    fun inviteEmails_areNormalizedDedupedAndExcludeMembers() {
        assertEquals(
            listOf("bea@x.io", "cy@x.io"),
            normalizeInviteEmails(listOf(" Bea@X.io", "bea@x.io", "", "  ", "me@x.io", "CY@x.io", "al@x.io"), excluded = setOf("me@x.io", "al@x.io"))
        )
        val error = assertThrows(IllegalArgumentException::class.java) { normalizeInviteEmails(listOf("not-an-email"), emptySet()) }
        assertEquals("not-an-email isn't a valid email address", error.message)
    }

    @Test
    fun groupInvitation_usesTheDeterministicId() {
        val group = Group(id = "g1", name = "Trip", memberIds = listOf("u1"), createdBy = "u1")
        val invitation = groupInvitation(group, "bea@x.io", "u1", "Al")
        assertEquals("g1__bea@x.io", invitation.id)
        assertEquals(InvitationStatus.PENDING, invitation.status)
        assertEquals("Trip", invitation.groupName)
    }
}
