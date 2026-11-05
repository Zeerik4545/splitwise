package com.example.splitwise.ui.search

import com.example.splitwise.ui.main.GlassIconButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.activity_no_matches_title
import com.example.splitwise.resources.search_back
import com.example.splitwise.resources.search_clear
import com.example.splitwise.resources.search_hint
import com.example.splitwise.resources.search_no_results
import com.example.splitwise.resources.search_prompt
import com.example.splitwise.resources.search_section_activity
import com.example.splitwise.resources.search_section_groups
import com.example.splitwise.resources.search_section_people
import com.example.splitwise.resources.search_title
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.Member
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.activity.searchAll
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.activity.DeletedExpenseDialog
import com.example.splitwise.ui.activity.TimelineRow
import com.example.splitwise.ui.activity.activityEvents
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.GroupItemCard
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import com.example.splitwise.ui.main.SectionHeader

private const val MAX_ACTIVITY_RESULTS = 25

/** One field over groups, people and activity; results grouped by kind, each opening its detail. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    uiState: SplitwiseUiState,
    onBack: () -> Unit,
    onGroupClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    modifier: Modifier = Modifier,
) {
    val me = uiState.currentUser?.id.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    var deletedId by rememberSaveable { mutableStateOf<String?>(null) }
    val events = remember(uiState) { uiState.activityEvents() }
    val results = remember(query, uiState, events) {
        searchAll(query, uiState.groups.map { it.group }, uiState.members.filter { it.id != me }, events)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.search_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.search_back))
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(Res.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(Res.string.search_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                query.isBlank() -> EmptyState(title = stringResource(Res.string.search_title), body = stringResource(Res.string.search_prompt))
                results.isEmpty -> EmptyState(
                    title = stringResource(Res.string.activity_no_matches_title),
                    body = stringResource(Res.string.search_no_results, query.trim()),
                )
                else -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp + LocalBottomGlassPadding.current)) {
                    // Groups ride their line (badge + your position on it), as on Overview.
                    val groups = results.groups.mapNotNull { g -> uiState.groups.find { it.group.id == g.id } }
                    if (groups.isNotEmpty()) {
                        item(key = "h-groups") { SectionHeader(stringResource(Res.string.search_section_groups)) }
                        itemsIndexed(groups, key = { _, it -> "g-${it.group.id}" }) { index, groupUi ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                        }
                    }
                    if (results.people.isNotEmpty()) {
                        item(key = "h-people") { SectionHeader(stringResource(Res.string.search_section_people)) }
                        itemsIndexed(results.people, key = { _, it -> "p-${it.id}" }) { index, person ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            PersonRow(person, onClick = { onPersonClick(person.id) })
                        }
                    }
                    if (results.events.isNotEmpty()) {
                        item(key = "h-activity") { SectionHeader(stringResource(Res.string.search_section_activity)) }
                        // Results, not a sequence: stations without a track, with dates since there are no day headers.
                        itemsIndexed(results.events.take(MAX_ACTIVITY_RESULTS), key = { _, it -> "e-${it.id}" }) { index, event ->
                            TimelineRow(
                                event = event,
                                currentUserId = me,
                                showDate = true,
                                dividerAbove = index > 0,
                                onClick = when (event) {
                                    is ActivityEvent.ExpenseAdded -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseEdited -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseDeleted -> { { deletedId = event.id } }
                                    is ActivityEvent.SettlementRecorded -> null
                                    is ActivityEvent.GroupChanged -> { { onGroupClick(event.event.groupId) } }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    (events.find { it.id == deletedId } as? ActivityEvent.ExpenseDeleted)?.let {
        DeletedExpenseDialog(it, me, onDismiss = { deletedId = null })
    }
}

/** A person: avatar (decorative), name and email. */
@Composable
private fun PersonRow(person: Member, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBadge(initials = person.initials, colorHex = person.avatarColorHex)
        Column(Modifier.weight(1f)) {
            Text(person.name, style = MaterialTheme.typography.titleMedium)
            if (person.email.isNotBlank()) {
                Text(person.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
