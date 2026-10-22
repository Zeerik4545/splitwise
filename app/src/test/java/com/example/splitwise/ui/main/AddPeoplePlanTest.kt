package com.example.splitwise.ui.main

import androidx.compose.runtime.saveable.SaverScope
import com.example.splitwise.data.model.Guest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Add people: the app, not the user, decides who becomes a member, an invitation or a guest. */
class AddPeoplePlanTest {

    private val friend = PersonPick("m:u1", "Sarah", memberId = "u1", email = "sarah@example.com")
    private val emailContact = PersonPick("e:1:zoe@example.com", "Zoe", email = "zoe@example.com")
    private val phoneContact = PersonPick("p:2", "Bilal", phone = "+923001234567")
    private val typedEmail = PersonPick("invite:max@example.com", "max@example.com", email = " Max@Example.com ")
    private val typedName = PersonPick("guest:sam", "Sam ")

    @Test
    fun owner_addsFriendsDirectly_invitesEmails_andMakesGuestsOfTheRest() {
        val plan = planAddPeople(listOf(friend, emailContact, phoneContact, typedEmail, typedName), isOwner = true)

        assertEquals(listOf("u1"), plan.memberIds)
        assertEquals(listOf("zoe@example.com", "max@example.com"), plan.inviteEmails)
        assertEquals(listOf("Bilal" to "+923001234567", "Sam" to null), plan.guests)
        assertEquals(5, plan.size)
    }

    @Test
    fun nonOwner_invitesFriendsByEmail_andAFriendWithoutOneBecomesAGuest() {
        val legacy = PersonPick("m:u2", "Old Placeholder", memberId = "u2")
        val plan = planAddPeople(listOf(friend, legacy, phoneContact), isOwner = false)

        assertEquals(emptyList<String>(), plan.memberIds)
        assertEquals(listOf("sarah@example.com"), plan.inviteEmails)
        assertEquals(listOf("Old Placeholder" to null, "Bilal" to "+923001234567"), plan.guests)
    }

    @Test
    fun someoneFoundByPhoneOrEmail_isPlannedLikeAFriend() {
        // Not a friend or co-member yet: the row it came from is the only difference.
        val found = PersonPick("m:user_sara", "Sara Malik", memberId = "user_sara", email = "sara.malik@test.dev")

        assertEquals(listOf("user_sara"), planAddPeople(listOf(found), isOwner = true).memberIds)
        val asMember = planAddPeople(listOf(found), isOwner = false)
        assertEquals(emptyList<String>(), asMember.memberIds)
        assertEquals(listOf("sara.malik@test.dev"), asMember.inviteEmails)
    }

    @Test
    fun duplicatesCollapse() {
        val plan = planAddPeople(listOf(emailContact, emailContact.copy(key = "invite:zoe@example.com"), typedName, typedName.copy(name = "sam")), isOwner = true)

        assertEquals(listOf("zoe@example.com"), plan.inviteEmails)
        assertEquals(listOf("Sam" to null), plan.guests)
    }

    @Test
    fun aRowIsTickedForTheSamePerson_byAccountThenAddressThenName() {
        // The new-group composer ticks rows from its draft: a member by id, an invitation by address, a guest by name.
        assertTrue(friend.isSame(PersonPick("m:u1", "Sarah", memberId = "u1")))
        assertTrue(emailContact.isSame(PersonPick("invite:zoe@example.com", "zoe@example.com", email = "Zoe@Example.com")))
        assertTrue(phoneContact.isSame(PersonPick("guest:bilal", "bilal ")))
        // An account is never the same as an address, even its own; a guest's name never matches an address.
        assertFalse(friend.isSame(PersonPick("invite:sarah@example.com", "sarah@example.com", email = "sarah@example.com")))
        assertFalse(typedName.isSame(PersonPick("e:3:sam@example.com", "Sam", email = "sam@example.com")))
    }

    @Test
    fun draftKeepsPhoneOnlyGuestsPhones() {
        val draft = GroupDraft(
            groupId = "g1",
            guests = listOf(Guest("guest_1", "Bilal"), Guest("guest_2", "Sam")),
            guestPhones = mapOf("guest_1" to "+923001234567"),
        )
        val saved = with(GroupDraft.Saver) { SaverScope { true }.save(draft) }!!

        assertEquals(draft, GroupDraft.Saver.restore(saved))
    }
}
