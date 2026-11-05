package com.example.splitwise.ui.expense.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.group_category_add
import com.example.splitwise.resources.group_category_new
import com.example.splitwise.resources.group_category_new_label
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.ui.components.icon

/**
 * One swipeable row of capsule chips: the presets, the chosen custom category, and "New category", which opens a
 * name field under the row. Lay it out edge to edge: the row and the field bring their own 16dp side gutters.
 */
@Composable
internal fun ExpenseCategoryPicker(selected: ExpenseCategory, onSelect: (ExpenseCategory) -> Unit, modifier: Modifier = Modifier) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    val rowState = rememberLazyListState()
    // The custom chip sits after the presets, usually off screen: bring it into view.
    LaunchedEffect(selected) { if (!selected.isPreset) rowState.animateScrollToItem(ExpenseCategory.presets.size) }
    val add = {
        ExpenseCategory.of(newName)?.let {
            onSelect(it)
            newName = ""
            adding = false
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(ExpenseCategory.presets + listOfNotNull(selected.takeUnless { it.isPreset })) { category ->
                FilterChip(
                    selected = selected == category,
                    onClick = { onSelect(category) },
                    label = { Text(category.displayName) },
                    leadingIcon = { Icon(category.icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            if (!adding) {
                item {
                    // An action, not a choice: AssistChip reads as a button to TalkBack.
                    AssistChip(
                        onClick = { adding = true },
                        label = { Text(stringResource(Res.string.group_category_new)) },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                        shape = CircleShape,
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
        if (adding) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it.take(ExpenseCategory.MAX_LENGTH) },
                label = { Text(stringResource(Res.string.group_category_new_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
                trailingIcon = {
                    IconButton(onClick = { add() }, enabled = newName.isNotBlank()) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(Res.string.group_category_add))
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
    }
}
