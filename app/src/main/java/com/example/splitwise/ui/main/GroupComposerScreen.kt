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
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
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
import com.example.splitwise.ui.contacts.ContactPickerDialog
import com.example.splitwise.ui.components.EmailWarning
import com.example.splitwise.ui.components.PickerOption
import com.example.splitwise.ui.components.SearchablePickerDialog
import com.example.splitwise.ui.components.emailIssueText
import com.example.splitwise.ui.components.rememberEmailIssue
import kotlinx.coroutines.launch

/**
 * Everything the composer collects before Create. Nothing is written until then, so Cancel leaves
 * nothing behind. [groupId] is generated once per composer and doubles as the idempotency key.
 */
data class GroupDraft(
    val groupId: String = newId(),
    val name: String = "",
    val currency: CurrencyCode = Currencies.default,
    val category: GroupCategory = GroupCategory.TRIP,
    val memberIds: List<String> = emptyList(),
    val guests: List<Guest> = emptyList(),
    val inviteEmails: List<String> = emptyList(),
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
                    ArrayList(it.inviteEmails),
                )
            },
            restore = {
                @Suppress("UNCHECKED_CAST")
                fun strings(i: Int) = it[i] as List<String>
                GroupDraft(
                    groupId = it[0] as String,
                    name = it[1] as String,
                    currency = CurrencyCode(it[2] as String),
                    category = GroupCategory.of(it[3] as String) ?: GroupCategory.TRIP,
                    memberIds = strings(4),
                    guests = strings(5).zip(strings(6)) { id, name -> Guest(id, name) },
                    inviteEmails = strings(7),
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
 * On success [onCreated] gets the new group's id; on failure the draft stays and the error shows.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GroupComposerScreen(
    currentUser: Member,
    people: List<Member>,
    onCreate: suspend (Group, List<String>) -> Result<Group>,
    onCreated: (groupId: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(stateSaver = GroupDraft.Saver) { mutableStateOf(GroupDraft(currency = currentUser.preferredCurrency)) }
    var guestInput by rememberSaveable { mutableStateOf("") }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var emailError by rememberSaveable { mutableStateOf<InviteEmailError?>(null) }
    var nameError by rememberSaveable { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var showPeoplePicker by rememberSaveable { mutableStateOf(false) }
    var showContacts by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }

    val candidates = people.filter { it.id != currentUser.id && !it.isGuest }
    val peopleById = candidates.associateBy { it.id }
    fun update(change: GroupDraft.() -> GroupDraft) {
        draft = draft.change()
        formError = null
    }

    fun addGuest() {
        val name = guestInput.trim()
        if (name.isEmpty()) return
        update { copy(guests = guests + Guest(Guest.ID_PREFIX + newId(), name.take(100))) }
        guestInput = ""
    }

    fun addEmail() {
        val error = validateInviteEmail(emailInput, currentUser.email, draft.inviteEmails)
        emailError = error
        if (error == null) {
            update { copy(inviteEmails = inviteEmails + Invitation.normalize(emailInput)) }
            emailInput = ""
        }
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
                onSuccess = { onCreated(it.id) },
                onFailure = { formError = it.message ?: resources.getString(R.string.composer_error_generic) },
            )
        }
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
                    IconButton(onClick = onCancel, enabled = !isSubmitting) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.composer_cancel))
                    }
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

            ComposerSection(stringResource(R.string.composer_people_title)) {
                OutlinedButton(onClick = { showPeoplePicker = true }, enabled = candidates.isNotEmpty()) {
                    Text(stringResource(R.string.composer_choose_people))
                }
                if (candidates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.composer_no_people),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RemovableChips(
                    labels = draft.memberIds.map { peopleById[it]?.name ?: it },
                    onRemove = { index -> update { copy(memberIds = memberIds - memberIds[index]) } },
                )
            }

            ComposerSection(stringResource(R.string.composer_guests_title)) {
                Text(
                    text = stringResource(R.string.composer_guests_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                InputWithAdd(
                    value = guestInput,
                    onValueChange = { guestInput = it },
                    label = stringResource(R.string.composer_guest_name_label),
                    addLabel = stringResource(R.string.composer_add_guest),
                    keyboardType = KeyboardType.Text,
                    onAdd = ::addGuest,
                )
                RemovableChips(
                    labels = draft.guests.map { it.name },
                    onRemove = { index -> update { copy(guests = guests - guests[index]) } },
                )
            }

            ComposerSection(stringResource(R.string.composer_invites_title)) {
                val emailIssue = rememberEmailIssue(emailInput)
                InputWithAdd(
                    value = emailInput,
                    onValueChange = {
                        emailInput = it
                        emailError = null
                    },
                    label = stringResource(R.string.composer_invite_email_label),
                    addLabel = stringResource(R.string.composer_add_invite),
                    keyboardType = KeyboardType.Email,
                    error = emailError?.let {
                        stringResource(
                            when (it) {
                                InviteEmailError.INVALID -> R.string.invite_error_invalid
                                InviteEmailError.SELF -> R.string.invite_error_self
                                InviteEmailError.DUPLICATE -> R.string.invite_error_duplicate
                            },
                        )
                    },
                    onAdd = ::addEmail,
                    warning = { EmailWarning(emailIssue, onUseSuggestion = { emailInput = it }) },
                )
                RemovableChips(
                    labels = draft.inviteEmails,
                    onRemove = { index -> update { copy(inviteEmails = inviteEmails - inviteEmails[index]) } },
                    warnings = draft.inviteEmails.map { email -> checkEmail(email)?.let { emailIssueText(it) } },
                )
                OutlinedButton(onClick = { showContacts = true }, shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                    Text(stringResource(R.string.contacts_from_contacts))
                }
                if (showContacts) {
                    ContactPickerDialog(
                        title = stringResource(R.string.contacts_title_invite),
                        includePhoneOnly = false,
                        onDismiss = { showContacts = false },
                        onPicked = { picked ->
                            // Same rules as a typed email; self and duplicates are skipped quietly.
                            val added = picked.mapNotNull { it.email }.fold(draft.inviteEmails) { list, email ->
                                if (validateInviteEmail(email, currentUser.email, list) == null) list + email else list
                            }
                            update { copy(inviteEmails = added) }
                            showContacts = false
                        },
                    )
                }
            }

            ComposerSummary(
                members = listOf(stringResource(R.string.name_you)) + draft.memberIds.map { peopleById[it]?.name ?: it },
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

    if (showPeoplePicker) {
        SearchablePickerDialog(
            title = stringResource(R.string.composer_choose_people),
            options = candidates.map { PickerOption(it.id, it.name, it.email) },
            selectedIds = draft.memberIds.toSet(),
            multiSelect = true,
            onDismiss = { showPeoplePicker = false },
            onConfirm = { ids ->
                // Keep the order people were picked in; new picks go to the end.
                update { copy(memberIds = memberIds.filter { it in ids } + candidates.map { it.id }.filter { it in ids && it !in memberIds }) }
                showPeoplePicker = false
            },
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
        else -> {
            val words = value.lowercase().split(' ')
            CustomCategoryIcons.firstOrNull { (keys, _) -> words.any { word -> keys.any(word::startsWith) } }?.second
                ?: Icons.Outlined.Category
        }
    }

// ponytail: keyword match on word starts, English + common Pakistani terms; add rows as users' categories show gaps.
private val CustomCategoryIcons: List<Pair<List<String>, ImageVector>> = listOf(
    listOf("work", "office", "team", "job", "colleague") to Icons.Outlined.Work,
    listOf("family", "parent", "cousin", "kid", "ammi", "abbu") to Icons.Outlined.FamilyRestroom,
    listOf("food", "dinner", "lunch", "breakfast", "restaurant", "cafe", "chai", "biryani") to Icons.Outlined.Restaurant,
    listOf("party", "wedding", "shaadi", "birthday", "event", "eid", "celebrat") to Icons.Outlined.Celebration,
    listOf("cricket", "football", "futsal", "sport", "gym", "padel", "tennis") to Icons.Outlined.SportsCricket,
    listOf("school", "class", "uni", "college", "study", "course") to Icons.Outlined.School,
    listOf("car", "ride", "commute", "fuel", "petrol") to Icons.Outlined.DirectionsCar,
    listOf("shop", "grocer", "mart") to Icons.Outlined.ShoppingCart,
    listOf("travel", "vacation", "holiday", "tour", "hike", "hiking", "camp") to Icons.Outlined.Luggage,
    listOf("flat", "house", "hostel", "rent", "roommate") to Icons.Outlined.Home,
    listOf("movie", "cinema", "game", "gaming", "netflix") to Icons.Outlined.Movie,
)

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
    error: String? = null,
    warning: @Composable () -> Unit = {},
) {
    val field = @Composable { fieldModifier: Modifier ->
        Column(fieldModifier) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error == null) warning() // one message under the field at a time; the error wins
        }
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
        // Side by side; top-aligned so an error line under the field doesn't move the button.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            field(Modifier.weight(1f))
            add(Modifier.padding(top = 12.dp)) // centres the 48dp button on the 56dp box under the 8dp label inset
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemovableChips(labels: List<String>, onRemove: (index: Int) -> Unit, warnings: List<String?> = emptyList()) {
    if (labels.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            InputChip(
                selected = false,
                onClick = { onRemove(index) },
                label = { Text(label) },
                leadingIcon = warnings.getOrNull(index)?.let { warning ->
                    { Icon(Icons.Outlined.WarningAmber, contentDescription = warning, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(InputChipDefaults.IconSize)) }
                },
                trailingIcon = {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.composer_remove_item, label), modifier = Modifier.size(18.dp))
                },
            )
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
