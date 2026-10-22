package com.example.splitwise.data

import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fake repository logs one group event per group / membership change, like the Firestore batches. */
class GroupActivityFakeTest {

    private val repo = DefaultSplitwiseRepository()

    private fun latest() = repo.groupEvents.value.first()

    @Test
    fun createGroup_logsCreatedOnce_withTheGroupIdAsEventId() = runTest {
        val draft = Group(id = newId(), name = "Team Office", memberIds = listOf("user_sarah"))
        repo.createGroup(draft, emptyList()).getOrThrow()
        repo.createGroup(draft, emptyList()).getOrThrow() // idempotent retry

        val created = repo.groupEvents.value.single()
        assertEquals(GroupEventType.GROUP_CREATED, created.type)
        assertEquals(draft.id, created.id)
        assertEquals(draft.id, created.groupId)
        assertEquals("user_me" to "Alex", created.actorId to created.actorName)

        val other = Group(id = newId(), name = "Flat", memberIds = listOf("user_sarah"))
        repo.addGroup(other).getOrThrow()
        repo.addGroup(other).getOrThrow()
        assertEquals(listOf(other.id, draft.id), repo.groupEvents.value.map { it.id })
    }

    @Test
    fun updateGroup_logsOnlyWhatChanged_andNothingWhenNothingDid() = runTest {
        repo.updateGroup("group_tokyo", "Tokyo 2027", GroupCategory.TRIP).getOrThrow()
        assertEquals(GroupEventType.GROUP_UPDATED, latest().type)
        assertEquals(mapOf(GroupEvent.OLD_NAME to "Trip to Tokyo 🇯🇵", GroupEvent.NEW_NAME to "Tokyo 2027"), latest().details)

        repo.updateGroup("group_tokyo", "Tokyo 2027", GroupCategory.HOME).getOrThrow()
        assertEquals(mapOf(GroupEvent.OLD_CATEGORY to "TRIP", GroupEvent.NEW_CATEGORY to "HOME"), latest().details)

        repo.updateGroup("group_tokyo", " Tokyo 2027 ", GroupCategory.HOME).getOrThrow()
        assertEquals(2, repo.groupEvents.value.size)
    }

    @Test
    fun guests_addedAndRemoved_areTheSubject() = runTest {
        val sana = repo.addGuest("group_tokyo", "Sana").getOrThrow()
        assertEquals(GroupEventType.GUEST_ADDED, latest().type)
        assertEquals(sana.id to "Sana", latest().subjectId to latest().subjectName)

        repo.removeFromGroup("group_tokyo", "guest_kenji").getOrThrow()
        assertEquals(GroupEventType.MEMBER_REMOVED, latest().type)
        assertEquals("guest_kenji" to "Kenji", latest().subjectId to latest().subjectName)
        assertEquals(listOf(Guest(sana.id, "Sana")), repo.getGroup("group_tokyo")!!.guests)
    }

    @Test
    fun addToGroup_ownerOnly_logsAddedWithTheMemberAsSubject() = runTest {
        repo.addToGroup("group_tokyo", "user_emma").getOrThrow()
        assertTrue("user_emma" in repo.getGroup("group_tokyo")!!.memberIds)
        assertEquals(GroupEventType.MEMBER_ADDED, latest().type)
        assertEquals("user_emma" to "Emma Watson", latest().subjectId to latest().subjectName)

        assertTrue(repo.addToGroup("group_tokyo", "user_emma").isFailure) // already in
        assertTrue(repo.addToGroup("group_lahore", "user_emma").isFailure) // David owns it
        assertEquals(listOf("user_me", "user_david"), repo.getGroup("group_lahore")!!.memberIds)
    }

    @Test
    fun acceptInvitation_thenLeave_logsJoinedViaInvite_thenLeft() = runTest {
        repo.acceptInvitation(Invitation.groupInviteId("group_ski", "alex@example.com")).getOrThrow()
        val joined = latest()
        assertEquals(GroupEventType.MEMBER_JOINED, joined.type)
        assertEquals("group_ski", joined.groupId)
        assertEquals("user_me", joined.subjectId)
        assertEquals(GroupEvent.VIA_INVITE, joined.details[GroupEvent.VIA])

        repo.leaveGroup("group_ski").getOrThrow()
        assertEquals(GroupEventType.MEMBER_LEFT, latest().type)
        assertEquals("user_me", latest().actorId)
    }

    @Test
    fun joinByLink_logsJoinedViaLink_onlyForANewMember() = runTest {
        val token = JoinLinks.tokenFrom(repo.joinLink("group_tokyo").getOrThrow())!!
        repo.joinByLink(token).getOrThrow() // Alex is already a member: no event
        assertTrue(repo.groupEvents.value.isEmpty())

        assertTrue(repo.signIn("emma.w@example.com", "password1") is AuthResult.Success)
        repo.joinByLink(token).getOrThrow()
        val joined = repo.groupEvents.value.single()
        assertEquals(GroupEventType.MEMBER_JOINED, joined.type)
        assertEquals("user_emma" to "Emma Watson", joined.actorId to joined.actorName)
        assertEquals(GroupEvent.VIA_LINK, joined.details[GroupEvent.VIA])
    }

    @Test
    fun refusedChanges_logNothing() = runTest {
        assertTrue(repo.leaveGroup("group_tokyo").isFailure) // the owner can't leave
        assertTrue(repo.removeFromGroup("group_apt", "user_emma").isFailure) // not the owner
        repo.setOnlineForTest(false)
        assertTrue(repo.addGuest("group_tokyo", "Sana").isFailure)
        assertTrue(repo.groupEvents.value.isEmpty())
    }
}
