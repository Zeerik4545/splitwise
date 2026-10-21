package com.example.splitwise.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.model.Expense
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.activity.searchAll
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.activity.ActivityEventRow
import com.example.splitwise.ui.activity.DeletedExpenseDialog
import com.example.splitwise.ui.activity.activityEvents
import com.example.splitwise.ui.common.EmptyState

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
                title = { Text(stringResource(R.string.search_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.search_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.search_hint)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                query.isBlank() -> EmptyState(title = stringResource(R.string.search_title), body = stringResource(R.string.search_prompt))
                results.isEmpty -> EmptyState(
                    title = stringResource(R.string.activity_no_matches_title),
                    body = stringResource(R.string.search_no_results, query.trim()),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (results.groups.isNotEmpty()) {
                        item(key = "h-groups") { Heading(stringResource(R.string.search_section_groups)) }
                        items(results.groups, key = { "g-${it.id}" }) { group ->
                            ListItem(
                                headlineContent = { Text(group.name) },
                                modifier = Modifier.clickable { onGroupClick(group.id) },
                            )
                        }
                    }
                    if (results.people.isNotEmpty()) {
                        item(key = "h-people") { Heading(stringResource(R.string.search_section_people)) }
                        items(results.people, key = { "p-${it.id}" }) { person ->
                            ListItem(
                                headlineContent = { Text(person.name) },
                                supportingContent = person.email.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                                modifier = Modifier.clickable { onPersonClick(person.id) },
                            )
                        }
                    }
                    if (results.events.isNotEmpty()) {
                        item(key = "h-activity") { Heading(stringResource(R.string.search_section_activity)) }
                        items(results.events.take(MAX_ACTIVITY_RESULTS), key = { "e-${it.id}" }) { event ->
                            ActivityEventRow(
                                event = event,
                                currentUserId = me,
                                showDate = true,
                                onClick = when (event) {
                                    is ActivityEvent.ExpenseAdded -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseEdited -> { { onExpenseClick(event.expense) } }
                                    is ActivityEvent.ExpenseDeleted -> { { deletedId = event.id } }
                                    is ActivityEvent.SettlementRecorded -> null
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

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
}
