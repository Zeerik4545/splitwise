package com.example.splitwise.ui.main

import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.components.matchesQuery
import com.example.splitwise.ui.settlement.recordPaymentFor
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M4 ViewModel state (invitations, guests, debts with their group) and the composer/search helpers. */
class GroupsViewModelTest {

    private suspend fun SplitwiseViewModel.loaded() = uiState.filter { it.isLoaded && it.currentUser != null }.first()

    @Test
    fun invitations_areSplitIntoIncomingAndOutgoing() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        val state = viewModel.loaded()

        assertEquals(listOf("group_ski"), state.incomingInvitations.map { it.groupId })
        assertTrue(state.outgoingInvitations.isNotEmpty())
        assertTrue(state.outgoingInvitations.all { it.invitedBy == "user_me" })
        assertTrue(state.incomingInvitations.none { it in state.outgoingInvitations })
    }

    @Test
    fun acceptingAnInvitation_movesTheGroupIntoState() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        val invitation = viewModel.loaded().incomingInvitations.single()

        viewModel.acceptInvitation(invitation.id).getOrThrow()
        // Groups and invitations are separate flows, so wait for the state where both have caught up
        // (an intermediate emission can show the group while the invite still looks pending).
        val state = viewModel.uiState.filter { s ->
            s.groups.any { it.group.id == "group_ski" } && s.incomingInvitations.none { it.id == invitation.id }
        }.first()

        assertTrue(state.groups.any { it.group.id == "group_ski" })
        assertTrue(state.incomingInvitations.isEmpty())
    }

    @Test
    fun groupMembers_includeGuestsFlaggedAsGuests_andPendingInvites() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        val tokyo = viewModel.loaded().groups.first { it.group.id == "group_tokyo" }

        val kenji = tokyo.members.single { it.id == "guest_kenji" }
        assertTrue(kenji.isGuest)
        assertEquals("Kenji", kenji.name)
        assertTrue(tokyo.members.filter { !it.isGuest }.none { Guest.isGuestId(it.id) })
        assertEquals(listOf("mia@example.com"), tokyo.pendingInvites.map { it.email })
        assertTrue(viewModel.loaded().displayMembers.any { it.id == "guest_kenji" })
        assertTrue("Guests never appear as friends", viewModel.loaded().members.none { it.isGuest })
    }

    @Test
    fun overviewDebts_carryTheirGroup_soSettlingRecordsIt() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        val state = viewModel.loaded()

        // Sample data: the only PKR debt comes from the Lahore group; the direct coffee debt has no group.
        val lahore = state.overallDebts.single { it.amount.currency == Currencies.PKR }
        assertEquals("group_lahore", lahore.groupId)
        assertTrue(state.overallDebts.any { it.groupId == null && it.toMemberId == "user_me" && it.fromMemberId == "user_sarah" })
        state.summaries.forEach { assertEquals(it.net, it.youAreOwed - it.youOwe) }

        // M6: the Record payment route opened from that Overview debt records it in the group, up to the debt.
        val route = recordPaymentFor(lahore)
        assertEquals("group_lahore", route.groupId)
        assertEquals(lahore.amount, viewModel.outstanding(lahore.fromMemberId, lahore.toMemberId, Currencies.PKR, route.groupId))
        assertTrue(viewModel.outstanding(lahore.toMemberId, lahore.fromMemberId, Currencies.PKR, route.groupId).isZero)
    }

    @Test
    fun leaveAndRemoveChecks_useMembershipPolicy() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        viewModel.loaded()

        assertTrue(viewModel.leaveBlockedReason("group_apt")!!.contains("Settle all balances"))
        assertTrue(viewModel.leaveBlockedReason("group_tokyo")!!.contains("owner"))
        assertTrue(viewModel.hasOpenBalance("group_tokyo", "user_sarah"))
        assertFalse(viewModel.hasOpenBalance("group_tokyo", "guest_kenji"))
    }

    @Test
    fun deleteGroup_ownerOnly_onceSettled_goneWithTheOwnersInvites() = runTest {
        val viewModel = SplitwiseViewModel(DefaultSplitwiseRepository())
        viewModel.loaded()

        assertTrue(viewModel.deleteBlockedReason("group_apt")!!.contains("owner"))
        assertTrue(viewModel.deleteBlockedReason("group_tokyo")!!.contains("Settle all balances"))
        assertTrue(viewModel.deleteGroup("group_tokyo").isFailure)

        val dinner = viewModel.createGroup(Group(id = "group_dinner", name = "Dinner", memberIds = listOf("user_me")), listOf("zoe@example.com")).getOrThrow()
        assertNull(viewModel.deleteBlockedReason(dinner.id))
        viewModel.deleteGroup(dinner.id).getOrThrow()
        val state = viewModel.uiState.first { s -> s.groups.none { it.group.id == dinner.id } }
        assertTrue(state.outgoingInvitations.none { it.groupId == dinner.id })
        assertTrue(state.groups.any { it.group.id == "group_tokyo" })
    }

    @Test
    fun inviteEmailValidation() {
        assertEquals(InviteEmailError.INVALID, validateInviteEmail("nope", "alex@example.com", emptyList()))
        assertEquals(InviteEmailError.SELF, validateInviteEmail(" ALEX@example.com ", "alex@example.com", emptyList()))
        assertEquals(InviteEmailError.DUPLICATE, validateInviteEmail("Zoe@example.com", "alex@example.com", listOf("zoe@example.com")))
        assertNull(validateInviteEmail("zoe@example.com", "alex@example.com", emptyList()))
    }

    @Test
    fun groupDraft_buildsTheGroupItCreates() {
        val draft = GroupDraft(
            groupId = "g1",
            name = "  Beach  ",
            currency = Currencies.EUR,
            category = GroupCategory.COUPLE,
            memberIds = listOf("user_sarah"),
            guests = listOf(Guest("guest_1", "Sam")),
        )
        val group = draft.toGroup()
        assertEquals("Beach", group.name)
        assertEquals(Currencies.EUR, group.currency)
        assertEquals(listOf("user_sarah"), group.memberIds)
        assertEquals(listOf(Guest("guest_1", "Sam")), group.guests)
        assertTrue(draft.hasOtherParticipants)
        assertFalse(GroupDraft(groupId = "g2").hasOtherParticipants)
    }

    @Test
    fun search_isCaseInsensitiveOverAnyField() {
        assertTrue(matchesQuery("", "anything"))
        assertTrue(matchesQuery("  sarah ", "Sarah Chen", null))
        assertTrue(matchesQuery("EXAMPLE.com", "Sarah", "sarah.chen@example.com"))
        assertFalse(matchesQuery("tokyo", "Apartment 4B", null))
    }
}
