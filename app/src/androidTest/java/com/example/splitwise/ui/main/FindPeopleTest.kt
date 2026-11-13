package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.ui.SplitwiseViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Finding registered people by phone number or email, on the in-memory repository: Sara Malik (sample data) has an
 * account and the number +92 300 1234567 but isn't connected to Alex.
 */
class FindPeopleTest {

  @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)

  private fun click(text: String) {
    rule.onNodeWithText(text).performClick()
    rule.waitForIdle()
  }

  private fun field(label: String): SemanticsNodeInteraction = rule.onNode(hasText(label) and hasSetTextAction())

  private fun waitFor(text: String) =
    rule.waitUntil(5_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

  private fun openAddFriend() {
    rule.setContent { AppShell(viewModel = viewModel) }
    rule.onNode(hasText("Groups & People") and hasClickAction()).performClick()
    rule.waitForIdle()
    click("People")
    click("Add friend")
  }

  @Test
  fun addFriend_byPhone_showsWhoItIs_thenAddsThem() {
    openAddFriend()
    field("Email or phone").performTextInput("+92 300 1234567")
    click("Add Friend")

    // Numbers aren't verified: the user sees the account before adding it, with the email masked.
    rule.onNodeWithText("Sara Malik").assertExists()
    rule.onNodeWithText("s•••@test.dev").assertExists()
    rule.onNodeWithText("sara.malik@test.dev").assertDoesNotExist()
    click("Add Friend")

    rule.waitUntil(5_000) { "user_sara" in repository.currentUser.value!!.friendIds }
    assertTrue("user_me" in repository.getMember("user_sara")!!.friendIds)
    rule.onNodeWithText("Add a Friend").assertDoesNotExist()
  }

  @Test
  fun addFriend_byPhone_noAccount_offersWhatsAppOrText_withoutAnInvitation() {
    openAddFriend()
    val invitationsBefore = repository.invitations.value
    field("Email or phone").performTextInput("+1 650 555 0100")
    click("Add Friend")

    rule.onNodeWithText("isn't on Bill Buddy yet. Send them an invite on WhatsApp or by text.", substring = true).assertExists()
    rule.onNodeWithText("WhatsApp").assertExists()
    rule.onNodeWithText("Text message").assertExists()
    assertEquals(invitationsBefore, repository.invitations.value)
    click("Not now")
    rule.onNodeWithText("Let them know").assertDoesNotExist()
  }

  @Test
  fun addFriend_invalidPhone_saysSo() {
    openAddFriend()
    field("Email or phone").performTextInput("+1 234 56")
    click("Add Friend")
    rule.onNodeWithText("Enter a valid phone number", substring = true).assertExists()
    rule.onNodeWithText("Sara Malik").assertDoesNotExist()
  }

  @Test
  fun addPeople_offersSomeoneFoundByPhone_pickedLikeAFriend() {
    var added: List<PersonPick>? = null
    rule.setContent {
      CompositionLocalProvider(LocalFindUser provides viewModel::findUser) {
        AddPeopleScreen(
          people = emptyList(),
          myEmail = "alex@example.com",
          takenEmails = emptySet(),
          takenGuestNames = emptySet(),
          onAdd = { added = it },
          onDismiss = {},
        )
      }
    }
    field("Name, email or phone").performTextInput("+92 300 1234567")
    waitFor("Sara Malik")
    rule.onNodeWithText("s•••@test.dev").assertExists()
    rule.onNodeWithText("Add “+92 300 1234567” as a guest").assertDoesNotExist()
    click("Sara Malik")
    click("Add (1)")

    rule.waitUntil(5_000) { added != null }
    assertEquals(listOf("user_sara"), planAddPeople(added!!, isOwner = true).memberIds)
    assertEquals(listOf("sara.malik@test.dev"), planAddPeople(added!!, isOwner = false).inviteEmails)
  }

  @Test
  fun addPeople_exactEmailOfAnAccount_isOfferedAsThatPerson_notAnInvite() {
    rule.setContent {
      CompositionLocalProvider(LocalFindUser provides viewModel::findUser) {
        AddPeopleScreen(emptyList(), "alex@example.com", emptySet(), emptySet(), onAdd = {}, onDismiss = {})
      }
    }
    field("Name, email or phone").performTextInput("sara.malik@test.dev")
    waitFor("Sara Malik")
    rule.onNodeWithText("Invite “sara.malik@test.dev”").assertDoesNotExist()
  }

  @Test
  fun newGroup_ownerAddsSomeoneFoundByPhone_asAMember() {
    rule.setContent { AppShell(viewModel = viewModel) }
    rule.onNode(hasText("Groups & People") and hasClickAction()).performClick()
    rule.waitForIdle()
    click("New group")
    field("Group name").performTextInput("Karachi Trip")

    // The composer's own search finds them; the row is picked in place.
    field("Name, email or phone").performTextInput("+92 300 1234567")
    waitFor("Sara Malik")
    rule.onNodeWithText("Add “+92 300 1234567” as a guest").assertDoesNotExist()
    rule.onNodeWithText("Sara Malik").performSemanticsAction(SemanticsActions.OnClick) // the row can sit under the dock
    rule.waitForIdle()

    // Shown by name, not by account id.
    rule.onNodeWithContentDescription("Remove Sara Malik").assertExists()
    click("Create group")
    rule.waitUntil(5_000) { repository.groups.value.any { it.name == "Karachi Trip" } }
    assertEquals(listOf("user_sara", "user_me"), repository.groups.value.first { it.name == "Karachi Trip" }.memberIds)
  }
}
