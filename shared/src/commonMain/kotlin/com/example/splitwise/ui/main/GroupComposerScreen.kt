package com.example.splitwise.ui.main

import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.ui.platform.BackHandler
import com.example.splitwise.ui.format.Formatters
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.add_people_search
import com.example.splitwise.resources.add_people_show_contacts
import com.example.splitwise.resources.add_people_show_friends
import com.example.splitwise.resources.badge_guest
import com.example.splitwise.resources.badge_invited
import com.example.splitwise.resources.composer_cancel
import com.example.splitwise.resources.composer_create
import com.example.splitwise.resources.composer_creating
import com.example.splitwise.resources.composer_currency_change
import com.example.splitwise.resources.composer_currency_fixed
import com.example.splitwise.resources.composer_error_generic
import com.example.splitwise.resources.composer_error_name
import com.example.splitwise.resources.composer_error_no_people
import com.example.splitwise.resources.composer_name_label
import com.example.splitwise.resources.composer_people_hint
import com.example.splitwise.resources.composer_people_title
import com.example.splitwise.resources.composer_title
import com.example.splitwise.resources.currency_label
import com.example.splitwise.resources.group_category_add
import com.example.splitwise.resources.group_category_label
import com.example.splitwise.resources.group_category_new
import com.example.splitwise.resources.group_category_new_label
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
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.ui.components.emailIssueText
import com.example.splitwise.ui.components.iconForCustomCategory
import com.example.splitwise.ui.contacts.rememberDeviceContacts
import com.example.splitwise.ui.expense.PanelMuted
import com.example.splitwise.ui.expense.composer.FieldError
import com.example.splitwise.ui.expense.composer.SectionLabel
import com.example.splitwise.ui.expense.composer.panelFieldColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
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
 * Full-screen group composer (route `NewGroup`), laid out like Add expense: an ink panel with the name and the
 * currency, the category capsules, then the people, picked in place from one list (friends and co-members by default,
 * the phone's contacts behind the button beside the search, or what's typed), with Create group floating below.
 * [people] are the user's friends and co-members.
 * On success [onCreated] gets the new group's id, after "Let them know" when there were email invites or guests with
 * a phone ([joinLink] makes the link it sends); on failure the draft stays and the error shows above the form.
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
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable(stateSaver = GroupDraft.Saver) { mutableStateOf(GroupDraft(currency = currentUser.preferredCurrency)) }
    var nameError by rememberSaveable { mutableStateOf(false) }
    var formError by rememberSaveable { mutableStateOf<String?>(null) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    // While creating, back (and iOS's edge swipe) waits, like the disabled close button.
    BackHandler(enabled = isSubmitting) {}
    var created by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) } // id, name; while "Let them know" shows
    // The people list: friends and co-members, or with the button beside the search, the phone's contacts.
    var query by rememberSaveable { mutableStateOf("") }
    var showContacts by rememberSaveable { mutableStateOf(false) }
    val deviceContacts = rememberDeviceContacts()
    val list = rememberLazyListState()

    val candidates = people.filter { it.id != currentUser.id && !it.isGuest && !it.deleted }
    val peopleById = candidates.associateBy { it.id }
    // The list can also pick someone found by email or phone who isn't in [people] yet: their names, by id.
    var foundNames by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    fun nameOf(id: String) = peopleById[id]?.name ?: foundNames[id] ?: id
    val phoneGuests = draft.guests.filter { it.id in draft.guestPhones }
    fun update(change: GroupDraft.() -> GroupDraft) {
        draft = draft.change()
        formError = null
    }

    // Everyone in the draft as the list's picks, so their rows show ticked.
    val picks = draft.memberIds.map { PersonPick("m:$it", nameOf(it), memberId = it, email = peopleById[it]?.email?.ifBlank { null }) } +
        draft.inviteEmails.map { PersonPick("invite:$it", it, email = it) } +
        draft.guests.map { PersonPick("guest:" + it.name.lowercase(), it.name) }

    /** A row ticked or unticked. The creator owns the group, so friends join directly ([planAddPeople]). */
    fun toggle(pick: PersonPick, on: Boolean) {
        if (on) {
            val plan = planAddPeople(listOf(pick), isOwner = true)
            val added = plan.guests.map { (name, phone) -> Guest(Guest.ID_PREFIX + newId(), name) to phone }
            pick.memberId?.takeIf { it !in peopleById }?.let { foundNames = foundNames + (it to pick.name) }
            update {
                copy(
                    memberIds = (memberIds + plan.memberIds).distinct(),
                    inviteEmails = (inviteEmails + plan.inviteEmails).distinct(),
                    guests = guests + added.map { it.first },
                    guestPhones = guestPhones + added.mapNotNull { (guest, phone) -> phone?.let { guest.id to it } },
                )
            }
        } else {
            val email = pick.email?.let(Invitation::normalize)
            val gone = draft.guests.filter { pick.memberId == null && email == null && it.name.equals(pick.name.trim(), ignoreCase = true) }.map { it.id }
            update {
                copy(
                    memberIds = memberIds.filterNot { it == pick.memberId },
                    inviteEmails = inviteEmails.filterNot { it == email },
                    guests = guests.filterNot { it.id in gone },
                    guestPhones = guestPhones - gone.toSet(),
                )
            }
        }
    }

    val noPeopleError = stringResource(Res.string.composer_error_no_people)
    fun create() {
        nameError = draft.name.isBlank()
        if (nameError || !draft.hasOtherParticipants) {
            if (!nameError) formError = noPeopleError
            scope.launch { list.animateScrollToItem(0) } // both errors show at the top
            return
        }
        scope.launch {
            isSubmitting = true
            val result = onCreate(draft.toGroup(), draft.inviteEmails)
            isSubmitting = false
            result.fold(
                onSuccess = { if (draft.inviteEmails.isEmpty() && phoneGuests.isEmpty()) onCreated(it.id) else created = it.id to it.name },
                onFailure = {
                    formError = it.userMessage ?: getString(Res.string.composer_error_generic)
                    list.animateScrollToItem(0) // the error shows above the form
                },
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

    val topBarHaze = remember { HazeState() }
    Scaffold(
        modifier = modifier,
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = list.canScrollBackward,
                title = { Text(stringResource(Res.string.composer_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onCancel, icon = Icons.Default.Close, contentDescription = stringResource(Res.string.composer_cancel), enabled = !isSubmitting)
                },
            )
        },
        // No inset padding from the Scaffold: the form runs to the bottom edge under the floating dock.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val backdrop = rememberGlassBackdrop()
        val density = LocalDensity.current
        var dockHeight by remember { mutableStateOf(0.dp) }
        // Nobody is in the group yet, so nothing is taken: someone in the draft stays listed, ticked.
        val peopleItems = addPeopleItems(
            query, { query = it }, candidates, currentUser.email, emptySet(), emptySet(), picks, ::toggle,
            contacts = deviceContacts.takeIf { showContacts },
            listPeople = !showContacts,
        )
        val typingInset = keyboardDockInset(dockHeight)
        Box(Modifier.fillMaxSize()) {
            // One list from the panel to the last person, so a long contacts list scrolls with the form, under the
            // glass top bar and the floating dock; its last row still clears the dock.
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxSize().padding(bottom = typingInset).hazeSource(topBarHaze).layerBackdrop(backdrop),
                contentPadding = PaddingValues(
                    start = 16.dp, top = padding.calculateTopPadding() + 16.dp, end = 16.dp, bottom = dockHeight - typingInset + 16.dp,
                ),
            ) {
                formError?.let { message -> item(key = "error") { Box(Modifier.padding(bottom = 8.dp)) { FieldError(message) } } }
                item(key = "name") {
                    NamePanel(
                        name = draft.name,
                        nameError = nameError,
                        onName = {
                            update { copy(name = it) }
                            nameError = false
                        },
                        currency = draft.currency,
                        onCurrency = { update { copy(currency = it) } },
                    )
                }
                item(key = "category") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(stringResource(Res.string.group_category_label), top = 16.dp)
                        CategoryChips(selected = draft.category, onSelect = { update { copy(category = it) } })
                    }
                }
                item(key = "people") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(stringResource(Res.string.composer_people_title), top = 16.dp)
                        Text(
                            text = stringResource(Res.string.composer_people_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            GlassSearchField(query, { query = it }, stringResource(Res.string.add_people_search), Modifier.weight(1f))
                            GlassIconButton(
                                inContent = true,
                                onClick = { showContacts = !showContacts },
                                // Shows what it switches to.
                                icon = if (showContacts) Icons.Outlined.People else Icons.Outlined.Contacts,
                                contentDescription = stringResource(if (showContacts) Res.string.add_people_show_friends else Res.string.add_people_show_contacts),
                            )
                        }
                    }
                }
                // Everyone added, however they join; tapping one takes them off.
                if (draft.hasOtherParticipants) {
                    item(key = "added") {
                        FlowRow(
                            Modifier.padding(top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            draft.memberIds.forEach { id ->
                                PersonChip(nameOf(id), onRemove = { update { copy(memberIds = memberIds - id) } })
                            }
                            draft.guests.forEach { guest ->
                                PersonChip(
                                    guest.name,
                                    onRemove = { update { copy(guests = guests - guest, guestPhones = guestPhones - guest.id) } },
                                    badge = stringResource(Res.string.badge_guest),
                                )
                            }
                            draft.inviteEmails.forEach { email ->
                                PersonChip(
                                    email,
                                    onRemove = { update { copy(inviteEmails = inviteEmails - email) } },
                                    badge = stringResource(Res.string.badge_invited),
                                    warning = checkEmail(email)?.let { emailIssueText(it) },
                                )
                            }
                        }
                    }
                }
                peopleItems()
            }

            // Floating dock: the primary action as orange glass, like Add expense's.
            GlassButton(
                onClick = ::create,
                backdrop = backdrop,
                enabled = !isSubmitting,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } }
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.composer_creating))
                } else {
                    Text(stringResource(Res.string.composer_create))
                }
            }
        }
    }
}

/**
 * The ink panel, like Add expense's: the group's name in large white type over most of the row, and its currency as a
 * compact glass capsule on the right. The name's error stays under the name.
 */
@Composable
private fun NamePanel(name: String, nameError: Boolean, onName: (String) -> Unit, currency: CurrencyCode, onCurrency: (CurrencyCode) -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val message = if (nameError) stringResource(Res.string.composer_error_name) else null
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(if (dark) InkSoft else Ink)
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TextField(
            value = name,
            onValueChange = onName,
            label = { Text(stringResource(Res.string.composer_name_label)) },
            textStyle = MaterialTheme.typography.headlineSmall,
            isError = message != null,
            supportingText = message?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            colors = panelFieldColors(),
            modifier = Modifier.weight(1f).semantics { message?.let { error(it) } },
        )
        // Centred on the field's 64dp box, not on the error under it.
        CurrencyPill(currency, onCurrency, Modifier.padding(top = 8.dp))
    }
}

/**
 * The currency ("PKR ▾") on a glass capsule over the ink, swelling and lighting under a finger like Add expense's
 * context capsule. It opens the supported currencies, with the reminder that the choice is final.
 */
@Composable
private fun CurrencyPill(selected: CurrencyCode, onSelect: (CurrencyCode) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val press = rememberLiquidPress()
    val anchor = rememberGlassMenuAnchor()
    val description = stringResource(Res.string.composer_currency_change, selected.code)
    Box(modifier) {
        Row(
            Modifier
                .glassMenuAnchor(anchor)
                .liquidPress(press, CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(interactionSource = null, indication = press, role = Role.Button) { open = true }
                .semantics { contentDescription = description }
                .heightIn(min = 48.dp)
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(selected.code, style = MaterialTheme.typography.titleSmall, color = Color.White)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PanelMuted, modifier = Modifier.size(20.dp))
        }
        GlassMenu(expanded = open, onDismissRequest = { open = false }, anchor = anchor, title = stringResource(Res.string.currency_label)) {
            GlassMenuCaption(stringResource(Res.string.composer_currency_fixed))
            Currencies.supported.forEach { currency ->
                GlassMenuItem(
                    text = currency.code,
                    detail = Formatters.currencyName(currency.code),
                    selected = currency == selected,
                    onClick = {
                        onSelect(currency)
                        open = false
                    },
                )
            }
        }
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

/** Preset capsules, the chosen custom category's capsule, and "New category", which opens a name field. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryChips(selected: GroupCategory, onSelect: (GroupCategory) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (GroupCategory.presets + listOfNotNull(selected.takeUnless { it.isPreset })).forEach { category ->
                PageCapsule(selected = selected == category, onClick = { onSelect(category) }) {
                    Icon(category.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(category.displayName, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (!adding) {
                // An action, not a choice: a button to TalkBack.
                PageCapsule(selected = null, onClick = { adding = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(Res.string.group_category_new), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (adding) {
            InputWithAdd(
                value = newName,
                onValueChange = { newName = it.take(GroupCategory.MAX_LENGTH) },
                label = stringResource(Res.string.group_category_new_label),
                addLabel = stringResource(Res.string.group_category_add),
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

/**
 * A capsule on the page (a category, "New category", someone added): 48dp, filled in the primary container when
 * [selected], outlined when not, and it swells and lights under a finger ([liquidPress]) instead of a grey ripple.
 * [selected] null makes it a plain button rather than one of a selectable group.
 */
@Composable
internal fun PageCapsule(selected: Boolean?, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val press = rememberLiquidPress()
    val on = selected == true
    Row(
        modifier
            .heightIn(min = 48.dp)
            .liquidPress(press, CircleShape)
            .background(if (on) scheme.primaryContainer else scheme.surface)
            .border(1.dp, if (on) scheme.primaryContainer else scheme.outlineVariant, CircleShape)
            .then(
                if (selected == null) Modifier.clickable(interactionSource = null, indication = press, role = Role.Button, onClick = onClick)
                else Modifier.selectable(selected = on, interactionSource = null, indication = press, role = Role.RadioButton, onClick = onClick),
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (on) scheme.onPrimaryContainer else scheme.onSurface) { content() }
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
