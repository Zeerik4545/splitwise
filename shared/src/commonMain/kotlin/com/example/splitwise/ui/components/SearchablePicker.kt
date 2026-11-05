package com.example.splitwise.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.splitwise.ui.format.Formatters
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.picker_done
import com.example.splitwise.resources.picker_no_matches
import com.example.splitwise.resources.picker_search
import com.example.splitwise.resources.picker_selected_count
import com.example.splitwise.resources.search_clear

/** One choosable row. [badge] is a short role label such as "guest". */
data class PickerOption(
    val id: String,
    val label: String,
    val supportingText: String? = null,
    val badge: String? = null,
)

/** Case-insensitive "contains" over any of [fields]; a blank query matches everything. */
fun matchesQuery(query: String, vararg fields: String?): Boolean {
    val q = query.trim()
    return q.isEmpty() || fields.any { it?.contains(q, ignoreCase = true) == true }
}

/** Small tonal label next to a name ("Owner", "Guest"). */
@Composable
fun RoleBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** A field that shows the current choice and opens a [SearchablePickerDialog] when tapped. */
@Composable
fun PickerField(
    value: String,
    actionDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Optional decorative mark before the value, e.g. a group's LineBadge. */
    leading: (@Composable () -> Unit)? = null,
) {
    OutlinedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(text = value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            // No description when it would only repeat the placeholder text.
            Icon(Icons.Default.ArrowDropDown, contentDescription = actionDescription.takeIf { it != value })
        }
    }
}

/**
 * Modal list with a search field. Single-select confirms on tap; multi-select shows checkboxes,
 * a selected-count summary and Done.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchablePickerDialog(
    title: String,
    options: List<PickerOption>,
    selectedIds: Set<String>,
    multiSelect: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selection by remember { mutableStateOf(selectedIds) }
    val visible = options.filter { matchesQuery(query, it.label, it.supportingText) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(vertical = 16.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .semantics { heading() },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(Res.string.picker_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = stringResource(Res.string.search_clear))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                if (visible.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.picker_no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(visible, key = { it.id }) { option ->
                        val selected = option.id in selection
                        val rowModifier = if (multiSelect) {
                            Modifier.toggleable(value = selected, role = Role.Checkbox) {
                                selection = if (it) selection + option.id else selection - option.id
                            }
                        } else {
                            Modifier.selectable(selected = selected, role = Role.RadioButton) { onConfirm(setOf(option.id)) }
                        }
                        Row(
                            modifier = rowModifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (multiSelect) Checkbox(checked = selected, onCheckedChange = null) else RadioButton(selected = selected, onClick = null)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(option.label, style = MaterialTheme.typography.bodyLarge)
                                    option.badge?.let { RoleBadge(it) }
                                }
                                option.supportingText?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (multiSelect) {
                        Text(
                            text = stringResource(Res.string.picker_selected_count, Formatters.count(selection.size)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
                    if (multiSelect) {
                        TextButton(onClick = { onConfirm(selection) }) { Text(stringResource(Res.string.picker_done)) }
                    }
                }
            }
        }
    }
}
