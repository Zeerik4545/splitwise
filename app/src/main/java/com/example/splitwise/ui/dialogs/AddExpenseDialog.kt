package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Split
import kotlin.math.round

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    groups: List<Group>,
    members: List<Member>,
    currentUserId: String,
    preselectedGroupId: String? = null,
    preselectedFriendId: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        amount: Double,
        paidById: String,
        splits: List<Split>,
        category: ExpenseCategory,
        groupId: String?,
        notes: String
    ) -> Unit
) {
    val friends = members.filter { it.id != currentUserId }

    // Mode: 0 = Split with Friend (1-on-1), 1 = Split with Group
    val initialTab = if (preselectedGroupId != null || friends.isEmpty()) 1 else 0
    var splitModeTab by remember { mutableIntStateOf(initialTab) }

    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ExpenseCategory.FOOD_AND_DRINKS) }

    // Friend 1-on-1 mode state
    var selectedFriendId by remember {
        mutableStateOf(preselectedFriendId ?: friends.firstOrNull()?.id ?: "")
    }
    // 0 = Equal (50/50), 1 = You paid, they owe full, 2 = They paid, you owe full
    var friendSplitOption by remember { mutableIntStateOf(0) }

    // Group mode state
    var selectedGroupId by remember { mutableStateOf(preselectedGroupId ?: groups.firstOrNull()?.id) }
    val activeGroup = groups.find { it.id == selectedGroupId }
    val eligibleMembers = remember(selectedGroupId, groups, members) {
        if (activeGroup != null) {
            members.filter { activeGroup.memberIds.contains(it.id) }
        } else {
            members
        }
    }
    var paidByIdGroup by remember(eligibleMembers) {
        mutableStateOf(eligibleMembers.find { it.id == currentUserId }?.id ?: eligibleMembers.firstOrNull()?.id ?: currentUserId)
    }
    val includedMemberIds = remember(eligibleMembers) {
        mutableStateMapOf<String, Boolean>().apply {
            eligibleMembers.forEach { put(it.id, true) }
        }
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Add an Expense",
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
                // Toggle between Split with Friend vs Split with Group
                TabRow(
                    selectedTabIndex = splitModeTab,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Tab(
                        selected = splitModeTab == 0,
                        onClick = { splitModeTab = 0 },
                        text = { Text("With a Friend", fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = splitModeTab == 1,
                        onClick = { splitModeTab = 1 },
                        text = { Text("With a Group", fontWeight = FontWeight.SemiBold) }
                    )
                }

                // Description
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMessage = null },
                    label = { Text("Description (e.g. Dinner, Uber, Coffee)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMessage = null },
                    label = { Text("Amount ($)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Category selector
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExpenseCategory.values().forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (splitModeTab == 0) {
                    // --- SPLIT WITH FRIEND (1-ON-1) ---
                    if (friends.isEmpty()) {
                        Text(
                            text = "No friends found. Please add a friend first from the Balances tab.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            text = "Choose Friend",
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
                            friends.forEach { friend ->
                                FilterChip(
                                    selected = selectedFriendId == friend.id,
                                    onClick = { selectedFriendId = friend.id },
                                    label = { Text(friend.name) }
                                )
                            }
                        }

                        val selectedFriend = friends.find { it.id == selectedFriendId } ?: friends.first()

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "How to split with ${selectedFriend.name}?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = friendSplitOption == 0,
                                onClick = { friendSplitOption = 0 },
                                label = { Text("Split equally (50 / 50)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            FilterChip(
                                selected = friendSplitOption == 1,
                                onClick = { friendSplitOption = 1 },
                                label = { Text("You paid, ${selectedFriend.name} owes full amount") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            FilterChip(
                                selected = friendSplitOption == 2,
                                onClick = { friendSplitOption = 2 },
                                label = { Text("${selectedFriend.name} paid, you owe full amount") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    // --- SPLIT WITH GROUP ---
                    if (groups.isNotEmpty()) {
                        Text(
                            text = "Group",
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
                            groups.forEach { group ->
                                FilterChip(
                                    selected = selectedGroupId == group.id,
                                    onClick = { selectedGroupId = group.id },
                                    label = { Text(group.name) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Paid By
                    Text(
                        text = "Paid by",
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
                        eligibleMembers.forEach { member ->
                            val label = if (member.id == currentUserId) "You" else member.name
                            FilterChip(
                                selected = paidByIdGroup == member.id,
                                onClick = { paidByIdGroup = member.id },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Split Between
                    Text(
                        text = "Split equally between",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    eligibleMembers.forEach { member ->
                        val isChecked = includedMemberIds[member.id] ?: true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    includedMemberIds[member.id] = checked
                                }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (member.id == currentUserId) "${member.name} (You)" else member.name,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    if (title.isBlank()) {
                        errorMessage = "Please enter an expense description"
                        return@Button
                    }
                    if (amount == null || amount <= 0.0) {
                        errorMessage = "Please enter a valid positive amount"
                        return@Button
                    }

                    if (splitModeTab == 0) {
                        // Friend 1-on-1 split
                        val friend = friends.find { it.id == selectedFriendId }
                        if (friend == null) {
                            errorMessage = "Please select a friend to split with"
                            return@Button
                        }

                        val (payerId, splits) = when (friendSplitOption) {
                            0 -> {
                                // 50/50
                                val half = round((amount / 2.0) * 100.0) / 100.0
                                val otherHalf = round((amount - half) * 100.0) / 100.0
                                currentUserId to listOf(
                                    Split(currentUserId, half),
                                    Split(friend.id, otherHalf)
                                )
                            }
                            1 -> {
                                // You paid, friend owes full amount
                                currentUserId to listOf(
                                    Split(friend.id, amount)
                                )
                            }
                            else -> {
                                // Friend paid, you owe full amount
                                friend.id to listOf(
                                    Split(currentUserId, amount)
                                )
                            }
                        }

                        onConfirm(
                            title.trim(),
                            amount,
                            payerId,
                            splits,
                            selectedCategory,
                            null, // null groupId indicates direct friend expense!
                            ""
                        )
                    } else {
                        // Group split
                        val selectedSplitMembers = eligibleMembers.filter { includedMemberIds[it.id] == true }
                        if (selectedSplitMembers.isEmpty()) {
                            errorMessage = "Select at least one member to split with"
                            return@Button
                        }

                        val share = round((amount / selectedSplitMembers.size) * 100.0) / 100.0
                        val splits = selectedSplitMembers.mapIndexed { index, member ->
                            val memberShare = if (index == selectedSplitMembers.size - 1) {
                                round((amount - (share * (selectedSplitMembers.size - 1))) * 100.0) / 100.0
                            } else {
                                share
                            }
                            Split(memberId = member.id, amount = memberShare)
                        }

                        onConfirm(
                            title.trim(),
                            amount,
                            paidByIdGroup,
                            splits,
                            selectedCategory,
                            selectedGroupId,
                            ""
                        )
                    }
                }
            ) {
                Text("Save Expense")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
