package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.data.model.Expense
import com.example.splitwise.data.model.ExpenseCategory
import com.example.splitwise.data.model.Group
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Split
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.domain.split.SplitEngine
import com.example.splitwise.domain.split.SplitMethod
import com.example.splitwise.domain.split.SplitResult
import com.example.splitwise.ui.components.CurrencyPicker
import com.example.splitwise.ui.components.messageRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Production-ready Add Expense Dialog featuring:
 * - Scalable picker controls (UX-06): Replaces unbounded horizontal chips with structured pickers.
 * - Per-field inline error feedback (UX-07): Highlights specific inputs with supporting text.
 * - Empty-state validation for groups (UX-08): Prevents recording orphaned multi-user expenses without a group.
 * - Money end to end: the amount is parsed with [MoneyParser] in the expense's currency (the group's,
 *   or the picked one for a direct expense) and split exactly with [SplitEngine].
 * - One client id per opening of the dialog, reused on retry, so a double submit stores one expense.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    groups: List<Group>,
    members: List<Member>,
    currentUserId: String,
    preselectedGroupId: String? = null,
    preselectedFriendId: String? = null,
    onDismiss: () -> Unit,
    onConfirm: suspend (Expense) -> Result<Expense>
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    // Idempotency key: generated once per dialog opening and reused for every retry.
    val expenseId = remember { newId() }
    var isSubmitting by remember { mutableStateOf(false) }
    val friends = members.filter { it.id != currentUserId }

    // Mode: 0 = Split with Friend (1-on-1), 1 = Split with Group
    val initialTab = when {
        preselectedGroupId != null -> 1
        preselectedFriendId != null -> 0
        groups.isNotEmpty() -> 1
        else -> 0
    }
    var splitModeTab by remember { mutableIntStateOf(initialTab) }

    // Form inputs
    var title by remember { mutableStateOf("") }
    var titleError by remember { mutableStateOf<String?>(null) }

    var amountText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }

    var selectedCategory by remember { mutableStateOf(ExpenseCategory.FOOD_AND_DRINKS) }

    // Friend 1-on-1 mode state
    var selectedFriendId by remember {
        mutableStateOf(preselectedFriendId ?: friends.firstOrNull()?.id ?: "")
    }
    var friendDropdownExpanded by remember { mutableStateOf(false) }
    var friendError by remember { mutableStateOf<String?>(null) }
    // 0 = Equal (50/50), 1 = You paid, they owe full, 2 = They paid, you owe full
    var friendSplitOption by remember { mutableIntStateOf(0) }

    // Group mode state
    var selectedGroupId by remember { mutableStateOf(preselectedGroupId ?: groups.firstOrNull()?.id) }
    var groupDropdownExpanded by remember { mutableStateOf(false) }
    var groupError by remember { mutableStateOf<String?>(null) }

    val activeGroup = groups.find { it.id == selectedGroupId }

    // Group expenses use the group's currency; direct expenses use the picked one.
    var directCurrency by remember { mutableStateOf(Currencies.default) }
    val currency = if (splitModeTab == 1) activeGroup?.currency ?: Currencies.default else directCurrency
    val eligibleMembers = remember(selectedGroupId, groups, members) {
        if (activeGroup != null) {
            members.filter { activeGroup.memberIds.contains(it.id) }
        } else {
            emptyList()
        }
    }

    var paidByIdGroup by remember(eligibleMembers) {
        mutableStateOf(eligibleMembers.find { it.id == currentUserId }?.id ?: eligibleMembers.firstOrNull()?.id ?: currentUserId)
    }
    var payerDropdownExpanded by remember { mutableStateOf(false) }

    val includedMemberIds = remember(eligibleMembers) {
        mutableStateMapOf<String, Boolean>().apply {
            eligibleMembers.forEach { put(it.id, true) }
        }
    }
    var splitSelectionError by remember { mutableStateOf<String?>(null) }

    var generalError by remember { mutableStateOf<String?>(null) }

    val canSubmit = when (splitModeTab) {
        0 -> friends.isNotEmpty() && selectedFriendId.isNotBlank()
        else -> groups.isNotEmpty() && selectedGroupId != null
    }

    AlertDialog(
        onDismissRequest = {
            if (!isSubmitting) onDismiss()
        },
        shape = RoundedCornerShape(20.dp),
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
                        onClick = {
                            splitModeTab = 0
                            generalError = null
                        },
                        text = { Text("With a Friend", fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = splitModeTab == 1,
                        onClick = {
                            splitModeTab = 1
                            generalError = null
                        },
                        text = { Text("With a Group", fontWeight = FontWeight.SemiBold) }
                    )
                }

                // Description with inline error (UX-07)
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleError = null
                        generalError = null
                    },
                    label = { Text("Description *") },
                    placeholder = { Text("e.g. Dinner, Uber, Coffee") },
                    isError = titleError != null,
                    supportingText = {
                        if (titleError != null) {
                            Text(titleError!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Amount with inline error (UX-07)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        amountError = null
                        generalError = null
                    },
                    label = { Text(stringResource(R.string.expense_amount_label, currency.code)) },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amountError != null,
                    supportingText = {
                        if (amountError != null) {
                            Text(amountError!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                if (splitModeTab == 0) {
                    Text(
                        text = stringResource(R.string.currency_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CurrencyPicker(selected = directCurrency, onSelect = {
                        directCurrency = it
                        amountError = null
                    })
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Category selector
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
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
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "No Friends Added Yet",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Add a friend by email from the Friends tab first to split expenses 1-on-1.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Friend to split with *",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        // Scalable friend picker dropdown (UX-06)
                        val currentSelectedFriend = friends.find { it.id == selectedFriendId } ?: friends.first()
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedCard(
                                onClick = { friendDropdownExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = currentSelectedFriend.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select friend")
                                }
                            }

                            DropdownMenu(
                                expanded = friendDropdownExpanded,
                                onDismissRequest = { friendDropdownExpanded = false }
                            ) {
                                friends.forEach { friend ->
                                    DropdownMenuItem(
                                        text = { Text(friend.name) },
                                        onClick = {
                                            selectedFriendId = friend.id
                                            friendDropdownExpanded = false
                                            friendError = null
                                        }
                                    )
                                }
                            }
                        }

                        if (friendError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = friendError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "How to split with ${currentSelectedFriend.name}?",
                            style = MaterialTheme.typography.labelMedium,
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
                                label = { Text("You paid, ${currentSelectedFriend.name} owes full amount") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            FilterChip(
                                selected = friendSplitOption == 2,
                                onClick = { friendSplitOption = 2 },
                                label = { Text("${currentSelectedFriend.name} paid, you owe full amount") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    // --- SPLIT WITH GROUP ---
                    if (groups.isEmpty()) {
                        // Empty state CTA when no groups exist (UX-08)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "No Groups Found",
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "You cannot record a group expense without a group. Please create a group from the Groups tab first, or switch to splitting 1-on-1 with a friend.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { splitModeTab = 0 },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Switch to Friend Split")
                                }
                            }
                        }
                    } else {
                        // Scalable group selector (UX-06)
                        Text(
                            text = "Group *",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val currentGroupName = activeGroup?.name ?: "Select a group"
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedCard(
                                onClick = { groupDropdownExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = currentGroupName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select group")
                                }
                            }

                            DropdownMenu(
                                expanded = groupDropdownExpanded,
                                onDismissRequest = { groupDropdownExpanded = false }
                            ) {
                                groups.forEach { group ->
                                    DropdownMenuItem(
                                        text = { Text(group.name) },
                                        onClick = {
                                            selectedGroupId = group.id
                                            groupDropdownExpanded = false
                                            groupError = null
                                        }
                                    )
                                }
                            }
                        }

                        if (groupError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = groupError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Scalable Paid-by selector (UX-06)
                        Text(
                            text = "Paid by",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val payerMember = eligibleMembers.find { it.id == paidByIdGroup }
                        val payerLabel = if (payerMember?.id == currentUserId) "You" else payerMember?.name ?: "Select payer"

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedCard(
                                onClick = { payerDropdownExpanded = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = payerLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select payer")
                                }
                            }

                            DropdownMenu(
                                expanded = payerDropdownExpanded,
                                onDismissRequest = { payerDropdownExpanded = false }
                            ) {
                                eligibleMembers.forEach { member ->
                                    val label = if (member.id == currentUserId) "${member.name} (You)" else member.name
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            paidByIdGroup = member.id
                                            payerDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Split participants
                        Text(
                            text = "Split equally between",
                            style = MaterialTheme.typography.labelMedium,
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
                                        splitSelectionError = null
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (member.id == currentUserId) "${member.name} (You)" else member.name,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        if (splitSelectionError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = splitSelectionError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                generalError?.let { error ->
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
                enabled = !isSubmitting && canSubmit,
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    val cleanTitle = title.trim()
                    var hasError = false

                    if (cleanTitle.isBlank()) {
                        titleError = "Please enter an expense description"
                        hasError = true
                    }

                    val total = when (val parsed = MoneyParser.parse(amountText, currency, Locale.getDefault())) {
                        is MoneyParseResult.Ok -> parsed.money
                        is MoneyParseResult.Invalid -> {
                            amountError = resources.getString(parsed.reason.messageRes())
                            null
                        }
                    }

                    if (hasError || total == null) return@Button

                    val payerId: String
                    val method: SplitMethod
                    val groupId: String?
                    if (splitModeTab == 0) {
                        // Friend 1-on-1 split
                        val friend = friends.find { it.id == selectedFriendId }
                        if (friend == null) {
                            friendError = "Please select a friend to split with"
                            return@Button
                        }
                        groupId = null
                        when (friendSplitOption) {
                            0 -> {
                                payerId = currentUserId
                                method = SplitMethod.Equal(listOf(currentUserId, friend.id))
                            }
                            1 -> {
                                payerId = currentUserId
                                method = SplitMethod.Exact(mapOf(friend.id to total.minorUnits))
                            }
                            else -> {
                                payerId = friend.id
                                method = SplitMethod.Exact(mapOf(currentUserId to total.minorUnits))
                            }
                        }
                    } else {
                        // Group split (UX-08: explicitly block if no group)
                        if (groups.isEmpty() || selectedGroupId == null) {
                            groupError = "Please select a group"
                            return@Button
                        }
                        val selectedSplitMembers = eligibleMembers.filter { includedMemberIds[it.id] == true }
                        if (selectedSplitMembers.isEmpty()) {
                            splitSelectionError = "Please select at least one member to split with"
                            return@Button
                        }
                        groupId = selectedGroupId
                        payerId = paidByIdGroup
                        method = SplitMethod.Equal(selectedSplitMembers.map { it.id })
                    }

                    val splits = when (val result = SplitEngine.allocate(total, method)) {
                        is SplitResult.Allocated -> result.shares.map { Split(it.memberId, it.amount) }
                        is SplitResult.Invalid -> {
                            generalError = resources.getString(R.string.expense_error_split_invalid)
                            return@Button
                        }
                    }

                    scope.launch {
                        isSubmitting = true
                        val result = onConfirm(
                            Expense(
                                id = expenseId,
                                groupId = groupId,
                                title = cleanTitle,
                                total = total,
                                paidById = payerId,
                                splits = splits,
                                category = selectedCategory
                            )
                        )
                        isSubmitting = false
                        if (result.isSuccess) {
                            onDismiss()
                        } else {
                            generalError = result.exceptionOrNull()?.localizedMessage ?: "Failed to save expense"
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
                    Text("Saving...")
                } else {
                    Text("Save Expense")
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
