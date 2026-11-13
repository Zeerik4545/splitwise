package com.example.splitwise.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.example.splitwise.data.SyncState
import com.example.splitwise.ui.SplitwiseUiState
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.InvitationStatus
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.money.Currencies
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

  /** Opens [name]'s detail, then its settings (members, invite link, leave) from the top bar's gear. */
  private fun openGroupSettings(name: String) {
    click(name)
    composeTestRule.onNodeWithContentDescription("Group settings").performClick()
    composeTestRule.waitForIdle()
  }

  /**
   * Taps a list row by its semantics: in the composer and on Add people a row can sit under the floating dock (or the
   * keyboard), where a touch would land on the dock instead.
   */
  private fun tapRow(text: String) {
    runCatching { scrollTo(hasText(text)) } // the composer is one list; on Add people the offered row is on screen already
    composeTestRule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()
  }

  /** In Add people's search (the composer's, or the full screen's): types [query] and taps the row it offers ([offer]). */
  private fun addTyped(query: String, offer: String) {
    field("Name, email or phone").performTextInput(query)
    composeTestRule.waitForIdle()
    tapRow(offer)
  }

  @Test
  fun composer_createWithPersonGuestAndInvite_opensGroupDetail() {
    setShell()
    openGroupsAndPeople()
    click("New group")

    field("Group name").performTextInput("Beach Trip")
    // The currency capsule on the name panel opens the supported currencies.
    composeTestRule.onNode(hasContentDescription("Currency:", substring = true)).performClick()
    composeTestRule.onNodeWithText("The currency can't be changed after the group is created.").assertExists()
    click("GBP")
    composeTestRule.onNodeWithContentDescription("Currency: GBP, change").assertExists()
    // One list in place: a friend (listed already), a typed name (a guest) and a typed address (an invitation).
    composeTestRule.onNodeWithText("On Bill Buddy").assertExists()
    tapRow("Sarah Chen")
    addTyped("Sam", "Add “Sam” as a guest")
    addTyped("zoe@example.com", "Invite “zoe@example.com”")

    // Everyone added shows as a chip that takes them off again.
    composeTestRule.onNodeWithContentDescription("Remove Sarah Chen").assertExists()
    composeTestRule.onNode(hasContentDescription("Remove Sam") and hasText("Guest")).assertExists()
    composeTestRule.onNode(hasContentDescription("Remove zoe@example.com") and hasText("Invited")).assertExists()
    composeTestRule.onNodeWithText("Summary").assertDoesNotExist()
    click("Create group")

    composeTestRule.waitUntil(5_000) { repository.groups.value.any { it.name == "Beach Trip" } }
    val created = repository.groups.value.first { it.name == "Beach Trip" }
    assertEquals(Currencies.GBP, created.currency)
    assertEquals(listOf("user_sarah", "user_me"), created.memberIds)
    assertEquals(listOf("Sam"), created.guests.map { it.name })
    val invite = repository.invitations.value.single { it.groupId == created.id }
    assertEquals(Invitation.groupInviteId(created.id, "zoe@example.com"), invite.id)

    // The app can't email by itself: "Let them know" offers the user's own apps, then the group opens.
    composeTestRule.onNodeWithText("Send zoe@example.com the link to join Beach Trip from your email, WhatsApp or texts.").assertExists()
    composeTestRule.onNodeWithText("Email").assertExists()
    click("Not now")

    // The composer was replaced by the new group's detail screen; "3 people" opens its members in the settings.
    composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("3 people")).fetchSemanticsNodes().isNotEmpty() }
    composeTestRule.onNodeWithContentDescription("Cancel new group").assertDoesNotExist()
    click("3 people")
    composeTestRule.onNodeWithText("Group Members").assertExists()
    scrollTo(hasText("Sam"))
    composeTestRule.onNodeWithText("Guest").assertExists()
    scrollTo(hasText("zoe@example.com"))
    composeTestRule.onNodeWithText("zoe@example.com").assertExists()

    // Back to the group, then back skips the composer and returns to the hub.
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Your balance in Beach Trip").assertExists()
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Search groups and people").assertExists()
  }

  @Test
  fun composer_rejectsOwnEmail_andRequiresAName() {
    setShell()
    openGroupsAndPeople()
    click("New group")

    field("Name, email or phone").performTextInput("alex@example.com")
    composeTestRule.onNodeWithText("You can't invite yourself").assertExists()
    composeTestRule.onNodeWithText("Invite “alex@example.com”").assertDoesNotExist()

    click("Create group")
    composeTestRule.onNodeWithText("Enter a group name").performScrollTo().assertExists()

    // Named, but nobody else: the form error shows above the form.
    field("Group name").performTextInput("Solo")
    click("Create group")
    composeTestRule.onNodeWithText("Add at least one person, guest or invitation.").performScrollTo().assertExists()
    assertTrue(repository.groups.value.none { it.name == "Solo" })
  }

  @Test
  fun composer_contactsButton_swapsFriendsForContacts_andSearchStillFindsFriends() {
    setShell()
    openGroupsAndPeople()
    click("New group")

    // Friends and co-members load at once.
    composeTestRule.onNodeWithText("On Bill Buddy").assertExists()
    scrollTo(hasText("Sarah Chen"))

    // The button beside the search swaps them for the phone's contacts (test installs grant READ_CONTACTS).
    composeTestRule.onNodeWithContentDescription("Show contacts").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithContentDescription("Show friends").assertExists()
    composeTestRule.onNodeWithText("Contacts").assertExists()
    composeTestRule.onNodeWithText("On Bill Buddy").assertDoesNotExist()

    // A search there still offers a friend who matches, picked like one: a member, not an invitation.
    field("Name, email or phone").performTextInput("Sarah Ch")
    tapRow("Sarah Chen")
    composeTestRule.onNodeWithContentDescription("Remove Sarah Chen").assertExists()

    composeTestRule.onNodeWithContentDescription("Show friends").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Contacts").assertDoesNotExist()
    composeTestRule.onNodeWithText("On Bill Buddy").assertExists()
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
    addTyped("Sam", "Add “Sam” as a guest")
    addTyped("zoe@example.com", "Invite “zoe@example.com”")
    composeTestRule.onNodeWithContentDescription("Show contacts").performClick()
    composeTestRule.waitForIdle()

    tester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("Road Trip").assertExists()
    composeTestRule.onNodeWithContentDescription("Remove Sam").assertExists()
    composeTestRule.onNodeWithContentDescription("Remove zoe@example.com").assertExists()
    composeTestRule.onNodeWithContentDescription("Show friends").assertExists() // still showing contacts
    click("Create group")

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

  // In the shell the rows are reached as TalkBack does: after scrollTo a row can sit under the floating glass tab bar,
  // which would take a touch. The swipe gesture is covered below and in SwipeActionsRowTest.
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun hub_deleteSentInvitation() {
    setShell()
    openGroupsAndPeople()
    val miaInvite = Invitation.groupInviteId("group_tokyo", "mia@example.com")
    scrollTo(hasText("mia@example.com"))
    // No Cancel any more: removing an invite is the row's swipe, or this action.
    composeTestRule.onNodeWithText("Cancel invite").assertDoesNotExist()
    composeTestRule.onNodeWithText("mia@example.com").performCustomAccessibilityActionWithLabel("Delete invitation to mia@example.com")
    composeTestRule.waitUntil(5_000) { repository.invitations.value.none { it.id == miaInvite } }
    composeTestRule.onNodeWithText("mia@example.com").assertDoesNotExist()
  }

  /** An invite cancelled before Cancel was removed still shows its status, and swipes away like any other. */
  @Test
  fun hub_oldCancelledInvite_showsItsStatus_andSwipesAway() {
    val cancelled = Invitation(
      id = Invitation.friendInviteId("user_me", "old@example.com"), email = "old@example.com", groupId = null, groupName = "",
      invitedBy = "user_me", inviterName = "Alex", status = InvitationStatus.CANCELLED,
    )
    val deleted = mutableListOf<Invitation>()
    composeTestRule.setContent {
      GroupsAndPeopleScreen(
        uiState = SplitwiseUiState(currentUser = repository.currentUser.value, isLoaded = true, outgoingInvitations = listOf(cancelled)),
        syncState = SyncState.Synced(fromCache = false, lastSyncedAt = null),
        onRetry = {}, onGroupClick = {}, onPersonClick = {}, onNewGroup = {}, openDialog = {},
        invitationActions = InvitationActions(
          accept = { Result.success(Unit) }, decline = { Result.success(Unit) }, joinLink = { Result.success("") }, showMessage = {},
          delete = { deleted += it; Result.success(Unit) },
        ),
      )
    }
    composeTestRule.onNodeWithText("Friend invitation · Cancelled").assertExists()
    composeTestRule.onNodeWithText("old@example.com").performTouchInput { swipeLeft() } // a full swipe
    composeTestRule.waitUntil(5_000) { deleted == listOf(cancelled) }
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun groupSettings_deletePendingInvite() {
    setShell()
    openGroupsAndPeople()
    openGroupSettings("Trip to Tokyo 🇯🇵")
    scrollTo(hasText("mia@example.com"))
    composeTestRule.onNodeWithText("mia@example.com").performCustomAccessibilityActionWithLabel("Delete invitation to mia@example.com")
    composeTestRule.waitUntil(5_000) { repository.invitations.value.none { it.email == "mia@example.com" } }
    composeTestRule.onNodeWithText("mia@example.com").assertDoesNotExist()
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
    composeTestRule.onNode(hasText("priya@example.com isn't on Bill Buddy yet", substring = true) and hasAnyAncestor(isDialog())).assertExists()
    click("Not now")
    composeTestRule.onNode(isDialog()).assertDoesNotExist()
  }

  @Test
  fun groupDetail_leaveSucceeds_returnsToList_withoutNoAccessScreen() {
    val skiInvite = repository.invitations.value.first { it.groupName.startsWith("Ski Weekend") }
    runBlocking { repository.acceptInvitation(skiInvite.id).getOrThrow() }
    setShell()
    openGroupsAndPeople()
    openGroupSettings(skiInvite.groupName)
    scrollTo(hasText("Leave group"))

    click("Leave group")
    composeTestRule.onNode(hasText("Leave group") and hasAnyAncestor(isDialog())).performClick() // confirm
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText("No access").assertDoesNotExist()
    composeTestRule.waitUntil(5_000) { "user_me" !in group(skiInvite.groupId!!).memberIds }
    composeTestRule.onNodeWithText("You left ${skiInvite.groupName}").assertExists()
    // Out of both the settings and the group's detail, back on the hub.
    composeTestRule.onNodeWithText("Search groups and people").assertExists()
  }

  @Test
  fun groupDetail_leaveBlockedWithPolicyMessage_whenBalanceOpen() {
    setShell()
    openGroupsAndPeople()
    openGroupSettings("Apartment 4B 🏠")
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
    openGroupSettings("Trip to Tokyo 🇯🇵")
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
  fun groupDetail_addPeople_nonOwnerInvitesFriendAndAddsGuest() {
    setShell()
    openGroupsAndPeople()
    openGroupSettings("Lahore Visit 🇵🇰") // David's group: Alex can't add members, only invite them
    click("Add people")

    composeTestRule.onNode(hasText("Share invite link") and hasAnyAncestor(isDialog())).assertExists() // Group settings has one too, behind
    composeTestRule.onNode(hasText("David Kim") and hasAnyAncestor(isDialog())).assertDoesNotExist() // already in
    click("Sarah Chen")
    addTyped("Bilal", "Add “Bilal” as a guest")
    click("Add (2)")

    composeTestRule.waitUntil(5_000) { group("group_lahore").guests.any { it.name == "Bilal" } }
    assertEquals(listOf("user_me", "user_david"), group("group_lahore").memberIds)
    val invite = repository.invitations.value.single { it.groupId == "group_lahore" }
    assertEquals(Invitation.groupInviteId("group_lahore", "sarah.chen@example.com"), invite.id)

    // The invitee gets "Let them know"; the guest had no phone.
    composeTestRule.onNodeWithText("Send sarah.chen@example.com the link to join Lahore Visit 🇵🇰 from your email, WhatsApp or texts.").assertExists()
    click("Not now")
    scrollTo(hasText("Bilal"))
    composeTestRule.onNodeWithText("Guest").assertExists()
  }

  @Test
  fun groupDetail_addPeople_ownerAddsFriendDirectly() {
    setShell()
    openGroupsAndPeople()
    openGroupSettings("Trip to Tokyo 🇯🇵") // Alex's group
    scrollTo(hasText("Add people"))
    // Semantic click: the scrolled-to header can sit under the floating glass tab bar.
    composeTestRule.onNodeWithText("Add people").performSemanticsAction(SemanticsActions.OnClick)
    composeTestRule.waitForIdle()

    // Test installs grant READ_CONTACTS, so the phone's contacts are listed (with or without email).
    composeTestRule.onNode(hasText("Contacts") and hasAnyAncestor(isDialog())).assertExists()
    // Kenji is already a guest here: not offered again.
    field("Name, email or phone").performTextInput("Kenji")
    composeTestRule.onNodeWithText("“Kenji” is already on the list").assertExists()
    composeTestRule.onNodeWithContentDescription("Clear search").performClick()
    click("Emma Watson")
    click("Add (1)")

    composeTestRule.waitUntil(5_000) { "user_emma" in group("group_tokyo").memberIds }
    assertTrue(repository.invitations.value.none { it.groupId == "group_tokyo" && it.email == "emma.w@example.com" })
    composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText("Added 1 person")).fetchSemanticsNodes().isNotEmpty() }
    composeTestRule.onNodeWithText("Let them know").assertDoesNotExist()
  }

  @Test
  fun groupDetail_oneListAndCapsules_membersSettleUpBalances() {
    setShell()
    openGroupsAndPeople()
    click("Trip to Tokyo 🇯🇵")

    // The panel names who the balance is with; the list says who paid and what it means for the user.
    composeTestRule.onNodeWithText("David Kim owes you $10.00").assertExists()
    scrollTo(hasText("Sushi Dinner at Shibuya"))
    composeTestRule.onNode(hasText("You paid $120.00") and hasText("you lent") and hasText("$80.00")).assertExists()
    scrollTo(hasText("Bullet Train to Kyoto"))
    composeTestRule.onNode(hasText("Sarah Chen paid $210.00") and hasText("you borrowed") and hasText("$70.00")).assertExists()
    composeTestRule.onNodeWithText("How your balance got here").assertDoesNotExist()

    // "4 people" (three members and a guest) opens the settings at the members.
    composeTestRule.onNode(hasScrollToNodeAction()).performScrollToIndex(0)
    click("4 people")
    composeTestRule.onNodeWithText("Group settings").assertExists()
    composeTestRule.onNodeWithText("Group Members").assertExists()
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    // Balances: the user first, then who owes whom, then who spent how much.
    click("Balances")
    composeTestRule.onNodeWithContentDescription("Settle up: David Kim owes you $10.00").assertExists()
    scrollTo(hasText("David Kim owes Sarah Chen"))
    composeTestRule.onNodeWithContentDescription("Settle up: David Kim owes Sarah Chen $100.00").assertExists()
    scrollTo(hasText("Total group spend: $330.00"))
    scrollTo(hasText("Paid $210.00"))
    composeTestRule.onNode(hasText("Paid $210.00") and hasText("is owed $100.00") and hasText("$110.00")).assertExists()
    composeTestRule.onNodeWithContentDescription("Back").performClick()
    composeTestRule.waitForIdle()

    // Settle up: the user's one debt here opens Record payment for it.
    composeTestRule.onNodeWithContentDescription("Settle up in Trip to Tokyo 🇯🇵").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText("Record payment") and hasClickAction()).assertExists()
    composeTestRule.onNodeWithText("David Kim owes you $10.00").assertExists()
  }
}
