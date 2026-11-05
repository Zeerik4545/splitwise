package com.example.splitwise.ui.contacts

import com.example.splitwise.ui.platform.LocalPlatformActions
import com.example.splitwise.ui.platform.SystemBarStyle
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.GlassIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.graphics.luminance
import com.example.splitwise.ui.platform.edgeToEdgeDialogProperties
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.contacts_add
import com.example.splitwise.resources.contacts_add_count
import com.example.splitwise.resources.contacts_add_description
import com.example.splitwise.resources.contacts_close
import com.example.splitwise.resources.contacts_continue
import com.example.splitwise.resources.contacts_denied_body
import com.example.splitwise.resources.contacts_denied_title
import com.example.splitwise.resources.contacts_disclosure_body
import com.example.splitwise.resources.contacts_disclosure_title
import com.example.splitwise.resources.contacts_empty_body
import com.example.splitwise.resources.contacts_empty_email_body
import com.example.splitwise.resources.contacts_empty_email_title
import com.example.splitwise.resources.contacts_empty_title
import com.example.splitwise.resources.contacts_hidden_no_email
import com.example.splitwise.resources.contacts_no_matches
import com.example.splitwise.resources.contacts_not_now
import com.example.splitwise.resources.contacts_open_settings
import com.example.splitwise.resources.contacts_search
import com.example.splitwise.data.contacts.DeviceContact
import com.example.splitwise.data.contacts.filterContacts
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.main.GlassSearchField
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import com.example.splitwise.ui.main.RowDivider
import com.example.splitwise.ui.main.scrollEdge

/**
 * Full-screen, searchable multi-select over the phone's contacts. It asks for READ_CONTACTS itself, after a short
 * disclosure. With [includePhoneOnly] false only email rows are offered (each one an email invitation); true adds a
 * phone row for each contact without an email, for sending a join link instead. [onPicked] gets the selection in
 * list order; the caller closes the dialog. With [single], tapping a row picks just that one (no checkboxes).
 */
@Composable
fun ContactPickerDialog(
    title: String,
    includePhoneOnly: Boolean,
    onDismiss: () -> Unit,
    onPicked: (List<DeviceContact>) -> Unit,
    single: Boolean = false,
) {
    val state = rememberDeviceContacts()
    val all = state.contacts
    val contacts = all?.let { list -> if (includePhoneOnly) list else list.filter { it.email != null } }
    val hidden = all.orEmpty().size - contacts.orEmpty().size
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }

    FullScreenDialog(
        title = title,
        onDismiss = onDismiss,
        actions = {
            if (state.access == ContactsAccess.Granted && !single) {
                val n = selected.size
                val description = if (n > 0) pluralStringResource(Res.plurals.contacts_add_description, n, Formatters.count(n)) else stringResource(Res.string.contacts_add)
                TextButton(
                    onClick = { onPicked(contacts.orEmpty().filter { it.key in selected }) },
                    enabled = n > 0,
                    // Announces the running count as rows are ticked.
                    modifier = Modifier.semantics {
                        contentDescription = description
                        liveRegion = LiveRegionMode.Polite
                    },
                ) {
                    Text(if (n > 0) stringResource(Res.string.contacts_add_count, Formatters.count(n)) else stringResource(Res.string.contacts_add))
                }
            }
        },
    ) {
        when {
            state.access != ContactsAccess.Granted ->
                ContactsAccessMessage(state, Modifier.fillMaxSize().verticalScroll(rememberScrollState()), onNotNow = onDismiss)
            contacts == null -> LoadingState()
            contacts.isEmpty() -> if (includePhoneOnly) {
                EmptyState(title = stringResource(Res.string.contacts_empty_title), body = stringResource(Res.string.contacts_empty_body))
            } else {
                EmptyState(title = stringResource(Res.string.contacts_empty_email_title), body = stringResource(Res.string.contacts_empty_email_body))
            }
            else -> {
                val visible = remember(contacts, query) { filterContacts(contacts, query) }
                // The list scrolls under the search field.
                val density = LocalDensity.current
                var headerHeight by remember { mutableStateOf(0.dp) }
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = headerHeight, end = 16.dp, bottom = 16.dp),
                    ) {
                        if (hidden > 0) {
                            item(key = "hidden") {
                                Text(
                                    pluralStringResource(Res.plurals.contacts_hidden_no_email, hidden, Formatters.count(hidden)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        }
                        if (visible.isEmpty()) {
                            item(key = "no_matches") { NoMatches(query) }
                        }
                        itemsIndexed(visible, key = { _, it -> it.key }) { index, contact ->
                            if (index > 0) RowDivider()
                            if (single) {
                                ContactRow(contact, selected = null) { onPicked(listOf(contact)) }
                            } else {
                                ContactRow(contact, contact.key in selected) {
                                    selected = if (it) selected + contact.key else selected - contact.key
                                }
                            }
                        }
                    }
                    GlassSearchField(
                        query,
                        { query = it },
                        stringResource(Res.string.contacts_search),
                        Modifier
                            .scrollEdge()
                            .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/**
 * A picker screen: edge to edge like the screens beneath, with a close button, [title] and [actions] on top. The
 * [content] column stops above the navigation bar and the keyboard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullScreenDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = edgeToEdgeDialogProperties()) {
        // No scrim bands at the bars, and bar icons that read on our ground.
        SystemBarStyle(lightIcons = MaterialTheme.colorScheme.background.luminance() <= 0.5f)
        // No tab pill in here, so the state views need no room for it.
        CompositionLocalProvider(LocalBottomGlassPadding provides 0.dp) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
                    TopAppBar(
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
                        navigationIcon = {
                            GlassIconButton(onClick = onDismiss, icon = Icons.Default.Close, contentDescription = stringResource(Res.string.contacts_close))
                        },
                        actions = actions,
                    )
                    content()
                }
            }
        }
    }
}

/** The disclosure before the system prompt, or the way back after a denial; nothing once access is granted. */
@Composable
internal fun ContactsAccessMessage(state: DeviceContactsState, modifier: Modifier = Modifier, onNotNow: (() -> Unit)? = null) {
    val actions = LocalPlatformActions.current
    when (state.access) {
        ContactsAccess.Granted -> Unit
        ContactsAccess.Ask -> PermissionMessage(
            title = stringResource(Res.string.contacts_disclosure_title),
            body = stringResource(Res.string.contacts_disclosure_body),
            actionLabel = stringResource(Res.string.contacts_continue),
            onAction = state.ask,
            onNotNow = onNotNow,
            modifier = modifier,
        )
        ContactsAccess.Denied -> PermissionMessage(
            title = stringResource(Res.string.contacts_denied_title),
            body = stringResource(Res.string.contacts_denied_body),
            actionLabel = stringResource(Res.string.contacts_open_settings),
            onAction = actions::openAppSettings,
            onNotNow = onNotNow,
            modifier = modifier,
            announce = true,
        )
    }
}

@Composable
private fun PermissionMessage(
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    onNotNow: (() -> Unit)?,
    modifier: Modifier,
    announce: Boolean = false,
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
        )
        Button(onClick = onAction, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(top = 4.dp)) { Text(actionLabel) }
        if (onNotNow != null) TextButton(onClick = onNotNow) { Text(stringResource(Res.string.contacts_not_now)) }
    }
}

@Composable
internal fun NoMatches(query: String) {
    Text(
        stringResource(Res.string.contacts_no_matches, query.trim()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** One address; the whole row toggles it. [selected] null: a single pick, the row is a button without a checkbox. */
@Composable
internal fun ContactRow(contact: DeviceContact, selected: Boolean?, onToggle: (Boolean) -> Unit) {
    // Colour keyed on the name, so a person's email rows share one avatar tone.
    PickRow(contact.name, contact.email ?: phoneForDisplay(contact.phone.orEmpty()), selected, onToggle) {
        AvatarBadge(initials = initialsOf(contact.name), colorHex = contact.name.hashCode().toLong())
    }
}

/** A person (or action) to pick: [leading] avatar or 40dp icon, [title] and [detail]; the whole row toggles. */
@Composable
internal fun PickRow(title: String, detail: String?, selected: Boolean?, onToggle: (Boolean) -> Unit, leading: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected == null) Modifier.clickable(role = Role.Button) { onToggle(true) }
                else Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = onToggle),
            )
            .heightIn(min = 56.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (selected != null) Checkbox(checked = selected, onCheckedChange = null)
    }
}

/** First letters of the first two words, whole code points so an emoji initial stays intact. */
private fun initialsOf(name: String) = name.split(' ').filter { it.isNotBlank() }.take(2)
    .joinToString("") { it.take(if (it.length > 1 && it[0].isHighSurrogate() && it[1].isLowSurrogate()) 2 else 1).uppercase() }
    .ifEmpty { "?" }
