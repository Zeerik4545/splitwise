package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.splitwise.ui.format.Formatters
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.add_people
import com.example.splitwise.resources.add_people_add_description
import com.example.splitwise.resources.add_people_contacts
import com.example.splitwise.resources.add_people_guest
import com.example.splitwise.resources.add_people_guest_detail
import com.example.splitwise.resources.add_people_invite
import com.example.splitwise.resources.add_people_invite_detail
import com.example.splitwise.resources.add_people_name_taken
import com.example.splitwise.resources.add_people_no_friends
import com.example.splitwise.resources.add_people_on_splitwise
import com.example.splitwise.resources.add_people_search
import com.example.splitwise.resources.add_people_share_detail
import com.example.splitwise.resources.composer_remove_item
import com.example.splitwise.resources.contacts_add
import com.example.splitwise.resources.contacts_add_count
import com.example.splitwise.resources.contacts_empty_body
import com.example.splitwise.resources.invite_error_duplicate
import com.example.splitwise.resources.invite_error_invalid
import com.example.splitwise.resources.invite_error_self
import com.example.splitwise.resources.join_share_link
import com.example.splitwise.data.PhoneNumbers
import com.example.splitwise.data.contacts.filterContacts
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.maskEmail
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.ledger.LedgerValidation
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.EmailWarning
import com.example.splitwise.ui.components.RoleBadge
import com.example.splitwise.ui.components.matchesQuery
import com.example.splitwise.ui.components.rememberEmailIssue
import com.example.splitwise.ui.contacts.ContactRow
import com.example.splitwise.ui.contacts.ContactsAccess
import com.example.splitwise.ui.contacts.ContactsAccessMessage
import com.example.splitwise.ui.contacts.DeviceContactsState
import com.example.splitwise.ui.contacts.FullScreenDialog
import com.example.splitwise.ui.contacts.NoMatches
import com.example.splitwise.ui.contacts.PickRow
import com.example.splitwise.ui.contacts.rememberDeviceContacts
import com.example.splitwise.ui.expense.composer.FieldError
import com.kyant.backdrop.backdrops.layerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The registered user a typed email or phone number belongs to, or null (SplitwiseViewModel.findUser; the shell
 * provides it). Lets Add people offer someone who isn't a friend or co-member yet.
 */
internal val LocalFindUser = compositionLocalOf<suspend (String) -> Member?> { { null } }

/**
 * Someone picked on the Add people screen: a Splitwise user ([memberId]: a friend, co-member, or someone found by
 * their email or phone number), or a contact or typed entry with an [email], or with only a name (and the contact's
 * [phone], kept for "Let them know").
 */
data class PersonPick(val key: String, val name: String, val memberId: String? = null, val email: String? = null, val phone: String? = null)

/** How the picks get in: [memberIds] directly, [inviteEmails] by invitation, [guests] (name to phone) as guests. */
data class AddPeoplePlan(val memberIds: List<String>, val inviteEmails: List<String>, val guests: List<Pair<String, String?>>) {
    val size: Int get() = memberIds.size + inviteEmails.size + guests.size
}

/**
 * The app picks the mechanism, never the user. A Splitwise user is added directly when the user owns the group
 * ([isOwner]; only the owner may add members), otherwise invited by their email. A contact or typed address is
 * invited. Anyone without an email becomes a guest at once, so they can be split with now and told by phone.
 */
fun planAddPeople(picks: List<PersonPick>, isOwner: Boolean): AddPeoplePlan {
    val members = mutableListOf<String>()
    val emails = mutableListOf<String>()
    val guests = mutableListOf<Pair<String, String?>>()
    for (pick in picks) when {
        pick.memberId != null && isOwner -> members += pick.memberId
        !pick.email.isNullOrBlank() -> emails += Invitation.normalize(pick.email)
        else -> guests += pick.name.trim().take(LedgerValidation.MAX_NAME_LENGTH) to pick.phone
    }
    return AddPeoplePlan(members.distinct(), emails.distinct(), guests.distinctBy { it.first.lowercase() })
}

/** The same person: the same account, else (neither has one) the same address, else (neither has that) the same name. */
internal fun PersonPick.isSame(other: PersonPick): Boolean = when {
    memberId != null || other.memberId != null -> memberId == other.memberId
    email != null || other.email != null -> email?.let(Invitation::normalize) == other.email?.let(Invitation::normalize)
    else -> name.trim().equals(other.name.trim(), ignoreCase = true)
}

private val PicksSaver = listSaver<List<PersonPick>, String>(
    save = { picks -> picks.flatMap { listOf(it.key, it.name, it.memberId.orEmpty(), it.email.orEmpty(), it.phone.orEmpty()) } },
    restore = { flat ->
        flat.chunked(5).map { (key, name, memberId, email, phone) ->
            PersonPick(key, name, memberId.ifEmpty { null }, email.ifEmpty { null }, phone.ifEmpty { null })
        }
    },
)

/**
 * One place to add people to a group that exists (Group settings): the shared [addPeopleItems] list under a floating
 * search field, the picks as chips above it, and Add (n) floating below. [people] are those not in yet; [takenEmails]
 * (normalized) and [takenGuestNames] (lowercase) are already in and left out. Group mode passes [onShareLink]. [onAdd]
 * gets the picks in order; the caller closes the screen, which stays busy until then.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddPeopleScreen(
    people: List<Member>,
    myEmail: String,
    takenEmails: Set<String>,
    takenGuestNames: Set<String>,
    onAdd: suspend (List<PersonPick>) -> Unit,
    onDismiss: () -> Unit,
    onShareLink: (() -> Unit)? = null,
) {
    val contactsState = rememberDeviceContacts()
    var query by rememberSaveable { mutableStateOf("") }
    var picks by rememberSaveable(stateSaver = PicksSaver) { mutableStateOf(emptyList<PersonPick>()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun toggle(pick: PersonPick, on: Boolean) {
        picks = if (on) picks + pick else picks.filterNot { it.isSame(pick) }
    }

    FullScreenDialog(title = stringResource(Res.string.add_people), onDismiss = { if (!busy) onDismiss() }) {
        val list = addPeopleItems(query, { query = it }, people, myEmail, takenEmails, takenGuestNames, picks, ::toggle, contactsState)
        // The list scrolls under the search field and the Add button, which floats on Liquid Glass.
        val backdrop = rememberGlassBackdrop()
        val density = LocalDensity.current
        var headerHeight by remember { mutableStateOf(0.dp) }
        var dockHeight by remember { mutableStateOf(0.dp) }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
                contentPadding = PaddingValues(start = 16.dp, top = headerHeight, end = 16.dp, bottom = dockHeight),
            ) {
                if (picks.isNotEmpty()) {
                    item(key = "picked") {
                        FlowRow(
                            Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            picks.forEach { pick -> PersonChip(pick.name, onRemove = { toggle(pick, false) }) }
                        }
                    }
                }
                if (onShareLink != null) {
                    item(key = "share") {
                        PickRow(stringResource(Res.string.join_share_link), stringResource(Res.string.add_people_share_detail), null, { onShareLink() }) {
                            RowIcon(Icons.Outlined.Share)
                        }
                    }
                }
                list()
            }
            GlassSearchField(
                query,
                { query = it },
                stringResource(Res.string.add_people_search),
                Modifier
                    .scrollEdge()
                    .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val n = picks.size
            val description = if (n > 0) pluralStringResource(Res.plurals.add_people_add_description, n, Formatters.count(n)) else null
            GlassButton(
                onClick = {
                    scope.launch {
                        busy = true
                        onAdd(picks)
                        busy = false
                    }
                },
                backdrop = backdrop,
                enabled = n > 0 && !busy,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                    .padding(16.dp)
                    // Announces the running count as rows are ticked.
                    .semantics {
                        description?.let { contentDescription = it }
                        liveRegion = LiveRegionMode.Polite
                    },
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                } else {
                    Text(if (n > 0) stringResource(Res.string.contacts_add_count, Formatters.count(n)) else stringResource(Res.string.contacts_add))
                }
            }
        }
    }
}

/**
 * Add people's list for [query], emitted into the caller's LazyColumn (the full-screen [AddPeopleScreen], or the
 * new-group composer under its own fields): a row for what was typed (an invitation or a guest) unless a row below is
 * already that person; On Splitwise, [people] matching the query plus whoever it finds by email or phone; and the
 * phone's [contacts] (null leaves the section out), behind the permission disclosure until they're allowed.
 * [people] are those not in yet; [takenEmails] (normalized) and [takenGuestNames] (lowercase) are already in and left
 * out. A row is ticked while [picks] has that person; [onToggle] picks or drops one. With [listPeople] false (the
 * composer showing contacts) Splitwise people show only once the query matches them.
 */
@Composable
internal fun addPeopleItems(
    query: String,
    onQueryChange: (String) -> Unit,
    people: List<Member>,
    myEmail: String,
    takenEmails: Set<String>,
    takenGuestNames: Set<String>,
    picks: List<PersonPick>,
    onToggle: (PersonPick, Boolean) -> Unit,
    contacts: DeviceContactsState?,
    listPeople: Boolean = true,
): LazyListScope.() -> Unit {
    val q = query.trim()
    // The account a typed phone number or email belongs to, kept with the query it was found for.
    val findUser = LocalFindUser.current
    var lookup by remember { mutableStateOf<Pair<String, Member?>?>(null) }
    LaunchedEffect(q) {
        val phone = PhoneNumbers.looksLikePhone(q)
        if (!phone && !isPlausibleEmail(Invitation.normalize(q))) return@LaunchedEffect
        if (phone) delay(400) // a server read per pause in typing, not per keystroke; emails match on the device
        lookup = q to findUser(q)
    }
    val peopleIds = remember(people) { people.mapTo(HashSet()) { it.id } }
    val found = lookup?.takeIf { it.first == q }?.second
        ?.takeIf { Invitation.normalize(it.email).let { email -> email != Invitation.normalize(myEmail) && email !in takenEmails } }
    // Friends and co-members matching the query, plus whoever it found: someone not connected yet is picked like a friend.
    val friends = people.filter { (listPeople || q.isNotEmpty()) && matchesQuery(q, it.name, it.email) }
        .let { list -> if (found == null || list.any { it.id == found.id }) list else list + found }
    // Contacts already in, or on Splitwise, are left out; a guest of the same name counts as in.
    val hiddenEmails = remember(people, takenEmails, myEmail, found) {
        takenEmails + (people + listOfNotNull(found)).map { Invitation.normalize(it.email) } + Invitation.normalize(myEmail)
    }
    val contactRows = remember(contacts?.contacts, query, hiddenEmails, takenGuestNames) {
        contacts?.contacts
            ?.filter { c -> c.email?.let { it !in hiddenEmails } ?: (c.name.lowercase() !in takenGuestNames) }
            ?.let { filterContacts(it, query) }
    }
    // A typed address or name is offered unless a row below already is that person.
    val exact = found != null || friends.any { it.name.equals(q, true) || it.email.equals(q, true) } ||
        contactRows.orEmpty().any { it.name.equals(q, true) || it.email == q.lowercase() }
    val pickedEmails = picks.mapNotNull { it.email }
    val pickedNames = picks.filter { it.email == null }.map { it.name.lowercase() }
    fun picked(pick: PersonPick) = picks.any { it.isSame(pick) }

    return {
        if (q.isNotEmpty() && !exact) {
            item(key = "typed") {
                TypedEntry(
                    query = q,
                    emailError = if ('@' in q) validateInviteEmail(q, myEmail, (takenEmails + pickedEmails).toList()) else null,
                    nameTaken = q.lowercase() in takenGuestNames || q.lowercase() in pickedNames,
                    onPick = {
                        onToggle(it, true)
                        onQueryChange("")
                    },
                    onUseSuggestion = onQueryChange,
                )
            }
        }
        if (friends.isNotEmpty()) {
            item(key = "friends_header") { SectionHeader(stringResource(Res.string.add_people_on_splitwise)) }
            itemsIndexed(friends, key = { _, it -> "m:" + it.id }) { index, member ->
                if (index > 0) RowDivider()
                val pick = PersonPick("m:" + member.id, member.name, memberId = member.id, email = member.email.ifBlank { null })
                // Someone found by number isn't connected to the user yet: enough of the email to recognise them.
                val detail = if (member.id in peopleIds) member.email.ifBlank { null } else maskEmail(member.email)
                PickRow(member.name, detail, picked(pick), { onToggle(pick, it) }) {
                    AvatarBadge(initials = member.initials, colorHex = member.avatarColorHex)
                }
            }
        } else if (contacts == null && q.isEmpty()) {
            // The composer's friends view with no one to list yet.
            item(key = "no_people") { Hint(stringResource(Res.string.add_people_no_friends)) }
        }
        if (contacts != null) {
            item(key = "contacts_header") { SectionHeader(stringResource(Res.string.add_people_contacts)) }
            when {
                contacts.access != ContactsAccess.Granted -> item(key = "contacts_access") {
                    ContactsAccessMessage(
                        contacts,
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large),
                    )
                }
                contactRows == null -> item(key = "contacts_loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                contactRows.isEmpty() -> item(key = "contacts_empty") {
                    if (q.isEmpty()) Hint(stringResource(Res.string.contacts_empty_body)) else NoMatches(q)
                }
                else -> itemsIndexed(contactRows, key = { _, it -> it.key }) { index, contact ->
                    if (index > 0) RowDivider()
                    val pick = PersonPick(contact.key, contact.name, email = contact.email, phone = contact.phone)
                    ContactRow(contact, picked(pick)) { onToggle(pick, it) }
                }
            }
        }
    }
}

/**
 * What the query offers when no row is that person: an invitation for an address ([emailError] when it can't be
 * invited), else the name as a guest ([nameTaken] when that guest is already on the list).
 */
@Composable
private fun TypedEntry(
    query: String,
    emailError: InviteEmailError?,
    nameTaken: Boolean,
    onPick: (PersonPick) -> Unit,
    onUseSuggestion: (String) -> Unit,
) {
    val email = Invitation.normalize(query)
    when {
        '@' in query && emailError == null -> Column {
            PickRow(stringResource(Res.string.add_people_invite, email), stringResource(Res.string.add_people_invite_detail), null, {
                onPick(PersonPick("invite:$email", email, email = email))
            }) { RowIcon(Icons.Outlined.Email) }
            EmailWarning(rememberEmailIssue(query), onUseSuggestion = onUseSuggestion)
        }
        emailError != null -> Box(Modifier.padding(vertical = 12.dp)) {
            FieldError(
                stringResource(
                    when (emailError) {
                        InviteEmailError.INVALID -> Res.string.invite_error_invalid
                        InviteEmailError.SELF -> Res.string.invite_error_self
                        InviteEmailError.DUPLICATE -> Res.string.invite_error_duplicate
                    },
                ),
            )
        }
        nameTaken -> Box(Modifier.padding(vertical = 12.dp)) { FieldError(stringResource(Res.string.add_people_name_taken, query)) }
        else -> PickRow(stringResource(Res.string.add_people_guest, query), stringResource(Res.string.add_people_guest_detail), null, {
            onPick(PersonPick("guest:" + query.lowercase(), query))
        }) { RowIcon(Icons.Outlined.PersonAddAlt) }
    }
}

/** An action row's icon in the 40dp avatar slot, so its text lines up with the people rows. */
@Composable
private fun RowIcon(icon: ImageVector) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
}

/**
 * Someone added, or about to be, on a [PageCapsule]; tapping removes them. [badge] says how they join ("Guest",
 * "Invited"); [warning] flags an address that looks mistyped.
 */
@Composable
internal fun PersonChip(label: String, onRemove: () -> Unit, badge: String? = null, warning: String? = null) {
    PageCapsule(selected = null, onClick = onRemove) {
        warning?.let {
            Icon(Icons.Outlined.WarningAmber, contentDescription = it, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        // Measured last, so a long address wraps instead of pushing the remove icon out.
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false))
        badge?.let { RoleBadge(it) }
        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.composer_remove_item, label), modifier = Modifier.size(18.dp))
    }
}
