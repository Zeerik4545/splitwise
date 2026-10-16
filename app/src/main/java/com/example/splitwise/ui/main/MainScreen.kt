package com.example.splitwise.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Debt
import com.example.splitwise.theme.SplitwiseTeal
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.dialogs.AddExpenseDialog
import com.example.splitwise.ui.dialogs.CreateGroupDialog
import com.example.splitwise.ui.dialogs.SettleUpDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: SplitwiseViewModel = viewModel { SplitwiseViewModel(DefaultSplitwiseRepository()) }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var selectedTabIndex by remember { mutableIntStateOf(0) }

    // Dialog state
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showSettleUpDialog by remember { mutableStateOf(false) }
    var selectedDebtForSettlement by remember { mutableStateOf<Debt?>(null) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var newFriendName by remember { mutableStateOf("") }
    var newFriendEmail by remember { mutableStateOf("") }

    // If a group is selected, show GroupDetailScreen
    val selectedGroup = uiState.groups.find { it.group.id == uiState.selectedGroupId }
    if (selectedGroup != null) {
        BackHandler {
            viewModel.selectGroup(null)
        }

        val groupExpenses = uiState.allExpenses.filter { it.groupId == selectedGroup.group.id }
        val groupDebts = viewModel.getGroupDebts(selectedGroup.group.id)
        val groupBalances = viewModel.getGroupBalances(selectedGroup.group.id)

        GroupDetailScreen(
            groupUi = selectedGroup,
            expenses = groupExpenses,
            debts = groupDebts,
            memberBalances = groupBalances,
            currentUserId = uiState.currentUser.id,
            onBack = { viewModel.selectGroup(null) },
            onAddExpense = { showAddExpenseDialog = true },
            onSettleUp = { debt ->
                selectedDebtForSettlement = debt
                showSettleUpDialog = true
            },
            onDeleteExpense = { id -> viewModel.deleteExpense(id) }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Splitwise",
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Groups") },
                        label = { Text("Groups") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SplitwiseTeal,
                            indicatorColor = SplitwiseTeal.copy(alpha = 0.15f)
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        icon = { Icon(Icons.Default.Person, contentDescription = "Friends & Balances") },
                        label = { Text("Balances") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SplitwiseTeal,
                            indicatorColor = SplitwiseTeal.copy(alpha = 0.15f)
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = "Activity") },
                        label = { Text("Activity") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SplitwiseTeal,
                            indicatorColor = SplitwiseTeal.copy(alpha = 0.15f)
                        )
                    )
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAddExpenseDialog = true },
                    containerColor = SplitwiseTeal,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = CircleShape
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Expense",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTabIndex) {
                    0 -> GroupsTab(
                        summary = uiState.summary,
                        groups = uiState.groups,
                        onGroupClick = { groupId -> viewModel.selectGroup(groupId) },
                        onCreateGroupClick = { showCreateGroupDialog = true }
                    )
                    1 -> BalancesTab(
                        summary = uiState.summary,
                        debts = uiState.overallDebts,
                        members = uiState.members,
                        currentUserId = uiState.currentUser.id,
                        onSettleDebt = { debt ->
                            selectedDebtForSettlement = debt
                            showSettleUpDialog = true
                        },
                        onAddFriendClick = { showAddFriendDialog = true }
                    )
                    2 -> ActivityTab(
                        expenses = uiState.allExpenses,
                        settlements = uiState.allSettlements,
                        members = uiState.members,
                        groups = uiState.groups.map { it.group },
                        currentUserId = uiState.currentUser.id,
                        onDeleteExpense = { id -> viewModel.deleteExpense(id) }
                    )
                }
            }
        }
    }

    // Add Expense Dialog
    if (showAddExpenseDialog) {
        AddExpenseDialog(
            groups = uiState.groups.map { it.group },
            members = uiState.members,
            currentUserId = uiState.currentUser.id,
            preselectedGroupId = uiState.selectedGroupId,
            onDismiss = { showAddExpenseDialog = false },
            onConfirm = { title, amount, paidById, splits, category, groupId, notes ->
                viewModel.addExpense(title, amount, paidById, splits, category, groupId, notes)
                showAddExpenseDialog = false
            }
        )
    }

    // Create Group Dialog
    if (showCreateGroupDialog) {
        CreateGroupDialog(
            availableMembers = uiState.members,
            currentUserId = uiState.currentUser.id,
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name, category, memberIds ->
                viewModel.addGroup(name, category, memberIds)
                showCreateGroupDialog = false
            },
            onAddNewMember = { name ->
                viewModel.addMember(name)
            }
        )
    }

    // Settle Up Dialog
    if (showSettleUpDialog) {
        SettleUpDialog(
            members = uiState.members,
            currentUserId = uiState.currentUser.id,
            prefilledDebt = selectedDebtForSettlement,
            onDismiss = {
                showSettleUpDialog = false
                selectedDebtForSettlement = null
            },
            onConfirm = { fromId, toId, amount ->
                viewModel.settleUp(fromId, toId, amount, uiState.selectedGroupId)
                showSettleUpDialog = false
                selectedDebtForSettlement = null
            }
        )
    }

    // Add Friend Dialog
    if (showAddFriendDialog) {
        AlertDialog(
            onDismissRequest = { showAddFriendDialog = false },
            title = { Text("Add a Friend", fontWeight = FontWeight.Bold) },
            text = {
                androidx.compose.foundation.layout.Column {
                    OutlinedTextField(
                        value = newFriendName,
                        onValueChange = { newFriendName = it },
                        label = { Text("Friend's Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxSize()
                    )
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(8.dp))
                    OutlinedTextField(
                        value = newFriendEmail,
                        onValueChange = { newFriendEmail = it },
                        label = { Text("Email (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFriendName.isNotBlank()) {
                            viewModel.addMember(newFriendName.trim(), newFriendEmail.trim())
                            newFriendName = ""
                            newFriendEmail = ""
                            showAddFriendDialog = false
                        }
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFriendDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
