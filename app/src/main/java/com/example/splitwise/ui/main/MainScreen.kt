package com.example.splitwise.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import com.example.splitwise.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.splitwise.data.DefaultSplitwiseRepository
import com.example.splitwise.data.model.Debt
import com.example.splitwise.theme.SplitwiseTeal
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.auth.AuthScreen
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.dialogs.AddExpenseDialog
import com.example.splitwise.ui.dialogs.CreateGroupDialog
import com.example.splitwise.ui.dialogs.SettleUpDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: SplitwiseViewModel = viewModel { SplitwiseViewModel(com.example.splitwise.data.SplitwiseRepositoryProvider.instance) }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val currentUser = uiState.currentUser
    if (currentUser == null) {
        // Show Sign Up / Sign In Screen
        AuthScreen(
            members = uiState.members,
            onSignUp = { name, email -> viewModel.signUp(name, email) },
            onSignIn = { email -> viewModel.signIn(email) },
            onQuickSignIn = { id -> viewModel.switchUser(id) },
            modifier = modifier
        )
        return
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }

    // Dialog state
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showSettleUpDialog by remember { mutableStateOf(false) }
    var selectedDebtForSettlement by remember { mutableStateOf<Debt?>(null) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var newFriendName by remember { mutableStateOf("") }
    var newFriendEmail by remember { mutableStateOf("") }

    // Friend detail navigation
    val selectedFriend = uiState.members.find { it.id == uiState.selectedFriendId }
    // Group detail navigation
    val selectedGroup = uiState.groups.find { it.group.id == uiState.selectedGroupId }

    if (selectedFriend != null) {
        BackHandler {
            viewModel.selectFriend(null)
        }

        val friendBalance = viewModel.getFriendBalance(selectedFriend.id)
        val sharedExpenses = viewModel.getSharedExpensesWithFriend(selectedFriend.id)
        val sharedSettlements = viewModel.getSharedSettlementsWithFriend(selectedFriend.id)

        FriendDetailScreen(
            friend = selectedFriend,
            balanceWithUser = friendBalance,
            sharedExpenses = sharedExpenses,
            sharedSettlements = sharedSettlements,
            currentUserId = currentUser.id,
            allMembers = uiState.members,
            allGroups = uiState.groups.map { it.group },
            onBack = { viewModel.selectFriend(null) },
            onAddExpenseWithFriend = { showAddExpenseDialog = true },
            onSettleUp = { debt ->
                selectedDebtForSettlement = debt
                showSettleUpDialog = true
            },
            onDeleteExpense = { id -> viewModel.deleteExpense(id) }
        )
    } else if (selectedGroup != null) {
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
            currentUserId = currentUser.id,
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = "Splitwise Logo",
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Splitwise",
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    actions = {
                        // User Profile Avatar button
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { showProfileDialog = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            AvatarBadge(
                                initials = currentUser.initials,
                                colorHex = currentUser.avatarColorHex,
                                size = 34.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = currentUser.name.split(" ").first(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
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
                        label = { Text("Friends") },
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
                        friends = uiState.friends,
                        members = uiState.members,
                        currentUserId = currentUser.id,
                        onSettleDebt = { debt ->
                            selectedDebtForSettlement = debt
                            showSettleUpDialog = true
                        },
                        onFriendClick = { friendId -> viewModel.selectFriend(friendId) },
                        onAddFriendClick = { showAddFriendDialog = true }
                    )
                    2 -> ActivityTab(
                        expenses = uiState.allExpenses,
                        settlements = uiState.allSettlements,
                        members = uiState.members,
                        groups = uiState.groups.map { it.group },
                        currentUserId = currentUser.id,
                        onDeleteExpense = { id -> viewModel.deleteExpense(id) }
                    )
                }
            }
        }
    }

    // Add Expense Dialog (Supports 1-on-1 Friend splits AND Group splits)
    if (showAddExpenseDialog) {
        AddExpenseDialog(
            groups = uiState.groups.map { it.group },
            members = uiState.members,
            currentUserId = currentUser.id,
            preselectedGroupId = uiState.selectedGroupId,
            preselectedFriendId = uiState.selectedFriendId,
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
            currentUserId = currentUser.id,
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
            currentUserId = currentUser.id,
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
                Column {
                    OutlinedTextField(
                        value = newFriendName,
                        onValueChange = { newFriendName = it },
                        label = { Text("Friend's Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newFriendEmail,
                        onValueChange = { newFriendEmail = it },
                        label = { Text("Email (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                    Text("Add Friend")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFriendDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // User Profile / Account Switcher Dialog
    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarBadge(
                        initials = currentUser.initials,
                        colorHex = currentUser.avatarColorHex,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(currentUser.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(currentUser.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Switch Account:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    uiState.members.filter { it.id != currentUser.id }.forEach { otherMember ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.switchUser(otherMember.id)
                                    showProfileDialog = false
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarBadge(initials = otherMember.initials, colorHex = otherMember.avatarColorHex, size = 30.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(otherMember.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = {
                            viewModel.signOut()
                            showProfileDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Log Out")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
