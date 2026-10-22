package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.ui.SplitwiseViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Test

/** M4 flows on the in-memory repository: group composer, members, invitations, search and pickers. */
class GroupsAndPeopleM4Test {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val repository = DefaultSplitwiseRepository()
  private val viewModel = SplitwiseViewModel(repository)

  private fun setShell() {
    composeTestRule.setContent { AppShell(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun openGroupsAndPeople() {
    composeTestRule.onNode(hasText("Groups & People") and hasClickAction()).performClick()
    composeTestRule.waitForIdle()
  }

  private fun click(text: String) {
    composeTestRule.onNodeWithText(text).performClick()
    composeTestRule.waitForIdle()
  }

  private fun field(label: String): SemanticsNodeInteraction = composeTestRule.onNode(hasText(label) and hasSetTextAction())

  /** Scrolls the screen's list until [matcher] is composed. */
  private fun scrollTo(matcher: SemanticsMatcher) {
    composeTestRule.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    composeTestRule.waitForIdle()
  }

  private fun group(id: String) = repository.groups.value.first { it.id == id }

  @Test
  fun composer_createWithPersonGuestAndInvite_opensGroupDetail() {
    setShell()
    openGroupsAndPeople()
    click("New group")

    field("Group name").performTextInput("Beach Trip")
    click("Choose people")
    click("Sarah Chen")
    click("Done")
    field("Guest name").performTextInput("Sam")
    click("Add guest")
    field("Email address").performScrollTo().performTextInput("zoe@example.com")
    click("Add invite")

    composeTestRule.onNodeWithText("Members (2): You, Sarah Chen").performScrollTo().assertExists()
    composeTestRule.onNodeWithText("Guests (1): Sam").assertExists()
    composeTestRule.onNodeWithText("Invitations (1): zoe@example.com").assertExists()
    composeTestRule.onNodeWithText("Create group").performScrollTo().performClick()

    composeTestRule.waitUntil(5_000) { repository.groups.value.any { it.name == "Beach Trip" } }
    val created = repository.groups.value.first { it.name == "Beach Trip" }
    assertEquals(listOf("user_sarah", "user_me"), created.memberIds)
    assertEquals(listOf("Sam"), created.guests.map { it.name })
    val invite = repository.invitations.value.single { it.groupId == created.id }
    assertEquals(Invitation.groupInviteId(created.id, "zoe@example.com"), invite.id)

    // The app can't email by itself: "Let them know" offers the user's own apps, then the group opens.
    composeTestRule.onNodeWithText("Send zoe@example.com the link to join Beach Trip from your email, WhatsApp or texts.").assertExists()
    composeTestRule.onNodeWithText("Email").assertExists()
    click("Not now")

    // The composer was replaced by the new group's detail screen.
    composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Group Members")).fetchSemanticsNodes().isNotEmpty() }
    composeTestRule.onNodeWithContentDescription("Cancel new group").assertDoesNotExist()
    scrollTo(hasText("Sam"))
    composeTestRule.onNodeWithText("Guest").assertExists()
    scrollTo(hasText("zoe@example.com"))
    composeTestRule.onNodeWithContentDescription("Cancel invite for zoe@example.com").assertExists()

    // Back skips the composer and returns to the hub.
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Search groups and people").assertExists()
  }

  @Test
  fun composer_rejectsOwnEmail_andRequiresAName() {
    setShell()
    openGroupsAndPeople()
    click("New group")

    field("Email address").performScrollTo().performTextInput("alex@example.com")
    click("Add invite")
    composeTestRule.onNodeWithText("You can't invite yourself").assertExists()

    composeTestRule.onNodeWithText("Create group").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Enter a group name").performScrollTo().assertExists()
  }

  @Test
  fun composer_draftSurvivesStateRestoration() {
    val me = Member("user_me", "Alex", "alex@example.com", isCurrentUser = true)
    val sarah = Member("user_sarah", "Sarah Chen", "sarah.chen@example.com")
    var created: Group? = null
    var createdEmails: List<String> = emptyList()
    val tester = StateRestorationTester(composeTestRule)
    tester.setContent {
      GroupComposerScreen(
        currentUser = me,
        people = listOf(me, sarah),
        onCreate = { group, emails ->
          created = group
          createdEmails = emails
          Result.success(group)
        },
        onCreated = {},
        onCancel = {},
        joinLink = { Result.success("https://splitwise-9d8c08.web.app/join/abcdefghijklmnopqrst") },
      )
    }
    field("Group name").performTextInput("Road Trip")
    field("Guest name").performTextInput("Sam")
    click("Add guest")
    field("Email address").performScrollTo().performTextInput("zoe@example.com")
    click("Add invite")

    tester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Road Trip").assertExists()
    composeTestRule.onNodeWithText("Guests (1): Sam").performScrollTo().assertExists()
    composeTestRule.onNodeWithText("Invitations (1): zoe@example.com").assertExists()
    composeTestRule.onNodeWithText("Create group").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    val group = checkNotNull(created)
    assertEquals("Road Trip", group.name)
    assertEquals(listOf("Sam"), group.guests.map { it.name })
    assertEquals(listOf("zoe@example.com"), createdEmails)
  }

  @Test
  fun hub_searchFiltersGroupsAndPeople() {
    setShell()
    openGroupsAndPeople()

    field("Search groups and people").performTextInput("TOKYO")
    composeTestRule.onNodeWithText("Trip to Tokyo 🇯🇵").assertExists()
    composeTestRule.onNodeWithText("Apartment 4B 🏠").assertDoesNotExist()

    click("People")
    composeTestRule.onNodeWithText("No results for \"TOKYO\"").assertExists()

    // The name is a placeholder, gone once there's a query: find the field by what was typed.
    field("TOKYO").performTextReplacement("sarah.chen@")
    composeTestRule.onNodeWithText("Sarah Chen").assertExists()
    composeTestRule.onNodeWithText("David Kim").assertDoesNotExist()
  }

  @Test
  fun hub_acceptIncomingInvitation_joinsGroup() {
    setShell()
    openGroupsAndPeople()
    composeTestRule.onNodeWithText("David Kim invited you to Ski Weekend ⛷️").assertExists()

    composeTestRule.onNodeWithContentDescription("Accept invitation to Ski Weekend ⛷️").performClick()

    composeTestRule.waitUntil(5_000) { "user_me" in group("group_ski").memberIds }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("David Kim invited you to Ski Weekend ⛷️").assertDoesNotExist()
    scrollTo(hasText("Ski Weekend ⛷️"))
    composeTestRule.onNodeWithText("Ski Weekend ⛷️").assertExists()
  }

  @Test
  fun hub_declineIncomingInvitation_doesNotJoin() {
    setShell()
    openGroupsAndPeople()

    composeTestRule.onNodeWithContentDescription("Decline invitation to Ski Weekend ⛷️").performClick()

    composeTestRule.waitUntil(5_000) { viewModel.uiState.value.incomingInvitations.isEmpty() }
    composeTestRule.onNodeWithText("David Kim invited you to Ski Weekend ⛷️").assertDoesNotExist()
    assertTrue("user_me" !in group("group_ski").memberIds)
  }

  @Test
  fun hub_cancelSentInvitation() {
    setShell()
    openGroupsAndPeople()
    val miaInvite = Invitation.groupInviteId("group_tokyo", "mia@example.com")
    scrollTo(hasContentDescription("Cancel invite for mia@example.com"))

    // Semantic click: after scrollTo the row can sit under the floating glass tab bar, which would take a touch.
    composeTestRule.onNodeWithContentDescription("Cancel invite for mia@example.com").performSemanticsAction(SemanticsActions.OnClick)

    composeTestRule.waitUntil(5_000) {
      repository.invitations.value.first { it.id == miaInvite }.status == InvitationStatus.CANCELLED
    }
  }

  @Test
  fun hub_sendSentInvitationAgain_opensLetThemKnow() {
    setShell()
    openGroupsAndPeople()
    scrollTo(hasContentDescription("Send the invite to mia@example.com again"))
    // The row's title is the address itself.
    composeTestRule.onNodeWithText("mia@example.com").assertExists()
    composeTestRule.onNodeWithText("Sent to mia@example.com").assertDoesNotExist()

    composeTestRule.onNodeWithContentDescription("Send the invite to mia@example.com again").performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText("Let them know") and hasAnyAncestor(isDialog())).assertExists()
    composeTestRule.onNodeWithText("Send mia@example.com the link to join Trip to Tokyo 🇯🇵 from your email, WhatsApp or texts.").assertExists()
    click("Not now")

    // A friend invitation re-sends the friend text.
    scrollTo(hasContentDescription("Send the invite to priya@example.com again"))
    composeTestRule.onNodeWithContentDescription("Send the invite to priya@example.com again").performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText("priya@example.com isn't on Splitwise yet", substring = true) and hasAnyAncestor(isDialog())).assertExists()
    click("Not now")
    composeTestRule.onNode(isDialog()).assertDoesNotExist()
  }

  @Test
  fun groupDetail_leaveSucceeds_returnsToList_withoutNoAccessScreen() {
    val skiInvite = repository.invitations.value.first { it.groupName.startsWith("Ski Weekend") }
    runBlocking { repository.acceptInvitation(skiInvite.id).getOrThrow() }
    setShell()
    openGroupsAndPeople()
    click(skiInvite.groupName)
    scrollTo(hasText("Leave group"))

    click("Leave group")
    composeTestRule.onNode(hasText("Leave group") and hasAnyAncestor(isDialog())).performClick() // confirm
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("No access").assertDoesNotExist()
    composeTestRule.waitUntil(5_000) { "user_me" !in group(skiInvite.groupId!!).memberIds }
    composeTestRule.onNodeWithText("You left ${skiInvite.groupName}").assertExists()
  }

  @Test
  fun groupDetail_leaveBlockedWithPolicyMessage_whenBalanceOpen() {
    setShell()
    openGroupsAndPeople()
    click("Apartment 4B 🏠")
    scrollTo(hasText("Leave group"))

    click("Leave group")

    composeTestRule.onNodeWithText("You can't leave yet").assertExists()
    composeTestRule.onNodeWithText("Settle all balances in Apartment 4B 🏠", substring = true).assertExists()
    click("OK")
    assertTrue("user_me" in group("group_apt").memberIds)
  }

  @Test
  fun groupDetail_ownerRemovesGuest_butNotMembersWithBalances() {
    setShell()
    openGroupsAndPeople()
    click("Trip to Tokyo 🇯🇵")
    scrollTo(hasText("Owner"))
    scrollTo(hasContentDescription("Remove Sarah Chen from Trip to Tokyo 🇯🇵"))
    composeTestRule.onNodeWithContentDescription("Remove Sarah Chen from Trip to Tokyo 🇯🇵").assertIsNotEnabled()

    scrollTo(hasContentDescription("Remove Kenji from Trip to Tokyo 🇯🇵"))
    composeTestRule.onNodeWithContentDescription("Remove Kenji from Trip to Tokyo 🇯🇵").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Remove Kenji?").assertExists()
    click("Remove")

    composeTestRule.waitUntil(5_000) { group("group_tokyo").guests.isEmpty() }
  }

  @Test
  fun groupDetail_addGuest_showsGuestBadge() {
    setShell()
    openGroupsAndPeople()
    click("Lahore Visit 🇵🇰")
    composeTestRule.onNodeWithContentDescription("More options for Lahore Visit 🇵🇰").performClick()
    click("Add guest")

    composeTestRule.onNodeWithText("Add a guest to Lahore Visit 🇵🇰").assertExists()
    field("Guest name").performTextInput("Bilal")
    click("Add guest") // the dialog's confirm button; the menu has closed

    composeTestRule.waitUntil(5_000) { group("group_lahore").guests.any { it.name == "Bilal" } }
    composeTestRule.waitForIdle()
    scrollTo(hasText("Bilal"))
    composeTestRule.onNodeWithText("Guest").assertExists()
  }

}
