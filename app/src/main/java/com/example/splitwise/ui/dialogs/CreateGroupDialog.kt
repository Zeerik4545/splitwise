package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.Member
import kotlinx.coroutines.launch

import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.ui.components.CurrencyPicker

/**
 * Group creation dialog featuring:
 * - Atomic member draft creation (UX-09): Quick-added members remain local to the draft
 *   and are only persisted upon group confirmation, preventing orphan records on cancel.
 * - Per-field inline error feedback (UX-07).
 */
@Composable
fun CreateGroupDialog(
    availableMembers: List<Member>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onConfirm: suspend (Group) -> Result<Group>,
    onAddNewMember: suspend (name: String) -> Result<Member>
) {
    val scope = rememberCoroutineScope()
    var isSubmitting by remember { mutableStateOf(false) }

    var groupName by remember { mutableStateOf("") }
    var groupNameError by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf(GroupCategory.TRIP) }
    var selectedCurrency by remember { mutableStateOf(Currencies.default) }
    // Idempotency key: one per dialog opening, reused if the create is retried.
    val groupId = remember { newId() }
    var newMemberName by remember { mutableStateOf("") }

    val otherMembers = availableMembers.filter { it.id != currentUserId }
    val selectedMemberIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            otherMembers.forEach { put(it.id, false) }
        }
    }

    // Pending members kept strictly local to the draft (UX-09)
    val draftNewMembers = remember { mutableStateListOf<String>() }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = {
            if (!isSubmitting) onDismiss()
        },
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Create a New Group",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = {
                        groupName = it
                        groupNameError = null
                        errorMessage = null
                    },
                    label = { Text("Group Name *") },
                    placeholder = { Text("e.g. Summer Vacation, Apartment 4B") },
                    isError = groupNameError != null,
                    supportingText = {
                        if (groupNameError != null) {
                            Text(groupNameError!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GroupCategory.values().forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.currency_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                CurrencyPicker(selected = selectedCurrency, onSelect = { selectedCurrency = it })
                Text(
                    text = stringResource(R.string.group_currency_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Add Friends to Group",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))

                if (availableMembers.none { it.id != currentUserId }) {
                    Text(
                        text = "No friends added yet. Type names below to add them to this group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                availableMembers.forEach { member ->
                    if (member.id != currentUserId) {
                        val isChecked = selectedMemberIds[member.id] ?: false
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedMemberIds[member.id] = checked
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                // Render draft pending members (UX-09)
                if (draftNewMembers.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Pending members (will be added with group):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        draftNewMembers.forEachIndexed { index, name ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• $name (new draft)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = { draftNewMembers.removeAt(index) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove $name",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick add a new friend locally to draft (UX-09)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newMemberName,
                        onValueChange = { newMemberName = it },
                        label = { Text("Add new person") },
                        placeholder = { Text("Friend's name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val cleanName = newMemberName.trim()
                            if (cleanName.isNotBlank() && !draftNewMembers.contains(cleanName)) {
                                draftNewMembers.add(cleanName)
                                newMemberName = ""
                            }
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Add Person to Draft")
                    }
                }

                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    val cleanGroupName = groupName.trim()
                    if (cleanGroupName.isBlank()) {
                        groupNameError = "Please enter a group name"
                        return@Button
                    }

                    scope.launch {
                        isSubmitting = true
                        // Atomically create any draft new members upon confirmation (UX-09)
                        val newlyCreatedIds = mutableListOf<String>()
                        var draftCreationError: String? = null

                        for (name in draftNewMembers) {
                            val res = onAddNewMember(name)
                            if (res.isSuccess) {
                                newlyCreatedIds.add(res.getOrThrow().id)
                            } else {
                                draftCreationError = res.exceptionOrNull()?.localizedMessage ?: "Failed to add $name"
                                break
                            }
                        }

                        if (draftCreationError != null) {
                            errorMessage = draftCreationError
                            isSubmitting = false
                            return@launch
                        }

                        val existingChosenIds = selectedMemberIds.filter { it.value }.keys.toList()
                        val allMemberIds = (existingChosenIds + newlyCreatedIds).distinct()

                        val result = onConfirm(
                            Group(
                                id = groupId,
                                name = cleanGroupName,
                                category = selectedCategory,
                                currency = selectedCurrency,
                                memberIds = allMemberIds
                            )
                        )
                        isSubmitting = false
                        if (result.isSuccess) {
                            onDismiss()
                        } else {
                            errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to create group"
                        }
                    }
                }
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Creating...")
                } else {
                    Text("Create Group")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss
            ) {
                Text("Cancel")
            }
        }
    )
}
