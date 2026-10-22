package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Guest
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.newId
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.domain.email.checkEmail
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.ui.components.CurrencyPicker
import com.example.splitwise.ui.components.emailIssueText
import com.example.splitwise.ui.components.iconForCustomCategory
import kotlinx.coroutines.launch

/**
 * Everything the composer collects before Create. Nothing is written until then, so Cancel leaves
 * nothing behind. [groupId] is generated once per composer and doubles as the idempotency key.
 * [guestPhones]: guest id to phone, for guests picked from contacts without an email ("Let them know" after Create).
 */
data class GroupDraft(
    val groupId: String = newId(),
    val name: String = "",
    val currency: CurrencyCode = Currencies.default,
    val category: GroupCategory = GroupCategory.TRIP,
    val memberIds: List<String> = emptyList(),
    val guests: List<Guest> = emptyList(),
    val inviteEmails: List<String> = emptyList(),
    val guestPhones: Map<String, String> = emptyMap(),
) {
    val hasOtherParticipants: Boolean get() = memberIds.isNotEmpty() || guests.isNotEmpty() || inviteEmails.isNotEmpty()

    fun toGroup(): Group = Group(
        id = groupId,
        name = name.trim(),
        category = category,
        currency = currency,
        memberIds = memberIds,
        guests = guests,
    )

    companion object {
        /** Survives rotation and process death (plain strings and string lists only). */
        val Saver = listSaver<GroupDraft, Any>(
            save = {
                listOf(
                    it.groupId, it.name, it.currency.code, it.category.value,
                    ArrayList(it.memberIds), ArrayList(it.guests.map(Guest::id)), ArrayList(it.guests.map(Guest::name)),
                    ArrayList(it.inviteEmails), ArrayList(it.guests.map { guest -> it.guestPhones[guest.id].orEmpty() }),
                )
            },
            restore = {
                @Suppress("UNCHECKED_CAST")
                fun strings(i: Int) = it[i] as List<String>
                val guests = strings(5).zip(strings(6)) { id, name -> Guest(id, name) }
                GroupDraft(
                    groupId = it[0] as String,
                    name = it[1] as String,
                    currency = CurrencyCode(it[2] as String),
                    category = GroupCategory.of(it[3] as String) ?: GroupCategory.TRIP,
                    memberIds = strings(4),
                    guests = guests,
                    inviteEmails = strings(7),
                    guestPhones = guests.zip(strings(8)).filter { (_, phone) -> phone.isNotEmpty() }.associate { (guest, phone) -> guest.id to phone },
                )
            },
        )
    }
}

enum class InviteEmailError { INVALID, SELF, DUPLICATE }

/** UI guidance for one invite email; the repository re-validates. */
fun validateInviteEmail(raw: String, myEmail: String, alreadyAdded: List<String>): InviteEmailError? {
    val email = Invitation.normalize(raw)
    return when {
        !isPlausibleEmail(email) || email.length > 100 -> InviteEmailError.INVALID
        email == Invitation.normalize(myEmail) -> InviteEmailError.SELF
        email in alreadyAdded -> InviteEmailError.DUPLICATE
        else -> null
    }
}

/**
 * Full-screen group composer (route `NewGroup`). [people] are the user's friends and co-members.
 * On success [onCreated] gets the new group's id, after "Let them know" when there were email invites or guests with
 * a phone ([joinLink] makes the link it sends); on failure the draft stays and the error shows.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupComposerScreen(
    currentUser: Member,
    people: List<Member>,
    onCreate: suspend (Group, List<String>) -> Result<Group>,
    onCreated: (groupId: String) -> Unit,
    onCancel: () -> Unit,
    joinLink: suspend (groupId: String) -> Result<String>,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(stateSaver = GroupDraft.Saver) { mutableStateOf(GroupDraft(currency = currentUser.preferredCurrency)) }
    var nameError by rememberSaveable { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddPeople by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var created by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) } // id, name; while "Let them know" shows

    val candidates = people.filter { it.id != currentUser.id && !it.isGuest }
    val peopleById = candidates.associateBy { it.id }
    // Add people can also pick someone found by email or phone who isn't in [people] yet: their names, by id.
    var foundNames by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    fun nameOf(id: String) = peopleById[id]?.name ?: foundNames[id] ?: id
    val phoneGuests = draft.guests.filter { it.id in draft.guestPhones }
    fun update(change: GroupDraft.() -> GroupDraft) {
        draft = draft.change()
        formError = null
    }

    fun create() {
        nameError = draft.name.isBlank()
        if (nameError) return
        if (!draft.hasOtherParticipants) {
            formError = resources.getString(R.string.composer_error_no_people)
            return
        }
        scope.launch {
            isSubmitting = true
            val result = onCreate(draft.toGroup(), draft.inviteEmails)
            isSubmitting = false
            result.fold(
                onSuccess = { if (draft.inviteEmails.isEmpty() && phoneGuests.isEmpty()) onCreated(it.id) else created = it.id to it.name },
                onFailure = { formError = it.message ?: resources.getString(R.string.composer_error_generic) },
            )
        }
    }

    created?.let { (id, name) ->
        SendGroupLinkDialog(
            groupName = name,
            to = draft.inviteEmails + phoneGuests.map { it.name },
            emails = draft.inviteEmails,
            phones = phoneGuests.map { draft.guestPhones.getValue(it.id) },
            joinLink = { joinLink(id) },
            onDismiss = { onCreated(id) },
        )
    }

    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        modifier = modifier,
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(R.string.composer_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onCancel, icon = Icons.Default.Close, contentDescription = stringResource(R.string.composer_cancel), enabled = !isSubmitting)
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(padding)
                .hazeSource(topBarHaze)
                .verticalScroll(scroll)
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ComposerSection(stringResource(R.string.mg_composer_basics)) {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = {
                        update { copy(name = it) }
                        nameError = false
                    },
                    label = { Text(stringResource(R.string.composer_name_label)) },
                    isError = nameError,
                    supportingText = if (nameError) ({ Text(stringResource(R.string.composer_error_name)) }) else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.currency_label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                CurrencyPicker(selected = draft.currency, onSelect = { update { copy(currency = it) } })
                Text(
                    text = stringResource(R.string.composer_currency_fixed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            ComposerSection(stringResource(R.string.group_category_label)) {
                CategoryChips(selected = draft.category, onSelect = { update { copy(category = it) } })
            }

            // Everyone added, however they join; Add people picks the way in.
            ComposerSection(stringResource(R.string.composer_people_title)) {
                Text(
                    text = stringResource(R.string.composer_people_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (draft.hasOtherParticipants) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        draft.memberIds.forEach { id ->
                            PersonChip(nameOf(id), onRemove = { update { copy(memberIds = memberIds - id) } })
                        }
                        draft.guests.forEach { guest ->
                            PersonChip(
                                guest.name,
                                onRemove = { update { copy(guests = guests - guest, guestPhones = guestPhones - guest.id) } },
                                badge = stringResource(R.string.badge_guest),
                            )
                        }
                        draft.inviteEmails.forEach { email ->
                            PersonChip(
                                email,
                                onRemove = { update { copy(inviteEmails = inviteEmails - email) } },
                                badge = stringResource(R.string.badge_invited),
                                warning = checkEmail(email)?.let { emailIssueText(it) },
                            )
                        }
                    }
                }
                OutlinedButton(onClick = { showAddPeople = true }, shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(R.string.add_people))
                }
            }

            ComposerSummary(
                members = listOf(stringResource(R.string.name_you)) + draft.memberIds.map(::nameOf),
                guests = draft.guests.map { it.name },
                invites = draft.inviteEmails,
            )

            formError?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Button(onClick = ::create, enabled = !isSubmitting, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
                if (isSubmitting) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(stringResource(R.string.composer_create))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showAddPeople) {
        AddPeopleScreen(
            people = candidates.filter { it.id !in draft.memberIds },
            myEmail = currentUser.email,
            takenEmails = (draft.inviteEmails + draft.memberIds.mapNotNull { peopleById[it]?.email?.let(Invitation::normalize) }).toSet(),
            takenGuestNames = draft.guests.mapTo(HashSet()) { it.name.lowercase() },
            onAdd = { picks ->
                // The creator owns the group, so friends join directly.
                val plan = planAddPeople(picks, isOwner = true)
                val added = plan.guests.map { (name, phone) -> Guest(Guest.ID_PREFIX + newId(), name) to phone }
                foundNames = foundNames + picks.mapNotNull { pick -> pick.memberId?.takeIf { it !in peopleById }?.let { it to pick.name } }
                update {
                    copy(
                        memberIds = (memberIds + plan.memberIds).distinct(),
                        inviteEmails = (inviteEmails + plan.inviteEmails).distinct(),
                        guests = guests + added.map { it.first },
                        guestPhones = guestPhones + added.mapNotNull { (guest, phone) -> phone?.let { guest.id to it } },
                    )
                }
                showAddPeople = false
            },
            onDismiss = { showAddPeople = false },
        )
    }
}

/** A group of related fields on a surfaceContainerLow block. */
@Composable
private fun ComposerSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        content()
    }
}

/** Decorative category icon (the chip's text names the category). Custom names get one picked from their words. */
internal val GroupCategory.icon: ImageVector
    get() = when (this) {
        GroupCategory.TRIP -> Icons.Outlined.Flight
        GroupCategory.HOME -> Icons.Outlined.Home
        GroupCategory.COUPLE -> Icons.Outlined.FavoriteBorder
        GroupCategory.OTHER -> Icons.Outlined.Groups
        else -> iconForCustomCategory(value)
    }

/** Preset chips, the chosen custom category's chip, and "New category", which opens a name field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryChips(selected: GroupCategory, onSelect: (GroupCategory) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (GroupCategory.presets + listOfNotNull(selected.takeUnless { it.isPreset })).forEach { category ->
                FilterChip(
                    selected = selected == category,
                    onClick = { onSelect(category) },
                    label = { Text(category.displayName) },
                    leadingIcon = { Icon(category.icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
            if (!adding) {
                FilterChip(
                    selected = false,
                    onClick = { adding = true },
                    label = { Text(stringResource(R.string.group_category_new)) },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                )
            }
        }
        if (adding) {
            InputWithAdd(
                value = newName,
                onValueChange = { newName = it.take(GroupCategory.MAX_LENGTH) },
                label = stringResource(R.string.group_category_new_label),
                addLabel = stringResource(R.string.group_category_add),
                keyboardType = KeyboardType.Text,
                onAdd = {
                    GroupCategory.of(newName)?.let {
                        onSelect(it)
                        newName = ""
                        adding = false
                    }
                },
            )
        }
    }
}

/** The Add button wraps under the field at large font sizes instead of squeezing it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InputWithAdd(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    addLabel: String,
    keyboardType: KeyboardType,
    onAdd: () -> Unit,
) {
    val field = @Composable { fieldModifier: Modifier ->
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            modifier = fieldModifier,
        )
    }
    val add = @Composable { buttonModifier: Modifier ->
        OutlinedButton(onClick = onAdd, enabled = value.isNotBlank(), shape = MaterialTheme.shapes.small, modifier = buttonModifier) { Text(addLabel) }
    }
    if (LocalDensity.current.fontScale >= 1.5f) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            field(Modifier.fillMaxWidth())
            add(Modifier)
        }
    } else {
        // Side by side; top-aligned with the field's box.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            field(Modifier.weight(1f))
            add(Modifier.padding(top = 12.dp)) // centres the 48dp button on the 56dp box under the 8dp label inset
        }
    }
}

@Composable
private fun ComposerSummary(members: List<String>, guests: List<String>, invites: List<String>) {
    // Flat: a heading and plain lines under the form blocks, not another card.
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.composer_summary_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        SummaryLine(stringResource(R.string.composer_summary_members, members.size), members)
        SummaryLine(stringResource(R.string.composer_summary_guests, guests.size), guests)
        SummaryLine(stringResource(R.string.composer_summary_invites, invites.size), invites)
    }
}

@Composable
private fun SummaryLine(label: String, values: List<String>) {
    Text(text = if (values.isEmpty()) label else "$label: ${values.joinToString()}", style = MaterialTheme.typography.bodyMedium)
}
