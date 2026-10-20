package com.example.splitwise.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Expense
import com.example.splitwise.domain.financial.CurrencyUtils
import com.example.splitwise.theme.SplitwiseTeal
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.auth.AuthScreen
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.dialogs.AddExpenseDialog
import com.example.splitwise.ui.dialogs.CreateGroupDialog
import com.example.splitwise.ui.dialogs.DeleteExpenseConfirmationDialog
import com.example.splitwise.ui.dialogs.SettleUpDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: SplitwiseViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val currentUser = uiState.currentUser
    if (currentUser == null) {
        // Show Sign Up / Sign In Screen
        AuthScreen(
            onSignUp = { name, email, password -> viewModel.signUp(name, email, password) },
            onSignIn = { email, password -> viewModel.signIn(email, password) },
            modifier = modifier
        )
        return
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Dialog state
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showSettleUpDialog by remember { mutableStateOf(false) }
    var selectedDebtForSettlement by remember { mutableStateOf<Debt?>(null) }
    var showAddFriendDialog by remember { mutableStateOf(false) }
    var isAddingFriend by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var newFriendName by remember { mutableStateOf("") }
    var newFriendEmail by remember { mutableStateOf("") }
    var addFriendError by remember { mutableStateOf<String?>(null) }

    // Destructive deletion state (UX-04, MF-05)
    var expenseToDelete by remember { mutableStateOf<Expense?>(null) }
    var isDeletingExpense by remember { mutableStateOf(false) }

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
            onDeleteExpense = { expense -> expenseToDelete = expense },
            snackbarHostState = snackbarHostState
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
            onDeleteExpense = { expense -> expenseToDelete = expense },
            snackbarHostState = snackbarHostState
        )
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo_azure),
                                contentDescription = "Splitwise Logo",
                                modifier = Modifier
                                    .size(38.dp)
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
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                                .clickable { showProfileDialog = true }
                                .padding(horizontal = 9.dp, vertical = 7.dp)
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
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Groups") },
                        label = { Text("Groups") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        icon = { Icon(Icons.Default.Person, contentDescription = "Friends & Balances") },
                        label = { Text("Friends") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = "Activity") },
                        label = { Text("Activity") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        )
                    )
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAddExpenseDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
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
                        onDeleteExpense = { expense -> expenseToDelete = expense }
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
            },
            onAddNewMember = { name ->
                viewModel.addMember(name)
            }
        )
    }

    // Settle Up Dialog (UX-05, MF-14 Context-Safe Settlement)
    if (showSettleUpDialog) {
        val selectedGroupId = uiState.selectedGroupId
        val selectedFriendId = uiState.selectedFriendId

        val (contextMembers, contextName, contextDebts) = when {
            selectedGroupId != null -> {
                val group = uiState.groups.find { it.group.id == selectedGroupId }
                Triple(
                    group?.members ?: uiState.members,
                    group?.group?.name ?: "Group",
                    viewModel.getGroupDebts(selectedGroupId)
                )
            }
            selectedFriendId != null -> {
                val friend = uiState.members.find { it.id == selectedFriendId }
                val friendBal = viewModel.getFriendBalance(selectedFriendId)
                val friendDebt = if (friendBal < -0.01) {
                    listOf(Debt(fromMemberId = currentUser.id, toMemberId = selectedFriendId, amount = -friendBal))
                } else if (friendBal > 0.01) {
                    listOf(Debt(fromMemberId = selectedFriendId, toMemberId = currentUser.id, amount = friendBal))
                } else {
                    emptyList()
                }
                Triple(
                    listOfNotNull(currentUser, friend),
                    friend?.name ?: "Friend",
                    friendDebt
                )
            }
            else -> {
                Triple(
                    listOf(currentUser) + uiState.friends.map { it.member },
                    null,
                    uiState.overallDebts
                )
            }
        }

        SettleUpDialog(
            members = contextMembers,
            currentUserId = currentUser.id,
            prefilledDebt = selectedDebtForSettlement,
            contextName = contextName,
            debts = contextDebts,
            onDismiss = {
                showSettleUpDialog = false
                selectedDebtForSettlement = null
            },
            onConfirm = { fromId, toId, amount ->
                viewModel.settleUp(fromId, toId, amount, selectedGroupId)
            }
        )
    }

    // Delete Expense Confirmation Dialog (UX-04, MF-05)
    val toDelete = expenseToDelete
    if (toDelete != null) {
        val payerName = if (toDelete.paidById == currentUser.id) "You" else uiState.members.find { it.id == toDelete.paidById }?.name ?: "Someone"
        DeleteExpenseConfirmationDialog(
            expense = toDelete,
            payerName = payerName,
            isDeleting = isDeletingExpense,
            onDismiss = {
                if (!isDeletingExpense) {
                    expenseToDelete = null
                }
            },
            onConfirm = {
                scope.launch {
                    isDeletingExpense = true
                    val result = viewModel.deleteExpense(toDelete.id)
                    isDeletingExpense = false
                    expenseToDelete = null

                    if (result.isSuccess) {
                        val formattedAmount = CurrencyUtils.formatAmount(toDelete.totalAmount)
                        val snackResult = snackbarHostState.showSnackbar(
                            message = "Deleted \"${toDelete.title}\" ($formattedAmount)",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (snackResult == SnackbarResult.ActionPerformed) {
                            // User clicked Undo: restore the deleted expense
                            viewModel.addExpense(
                                title = toDelete.title,
                                amount = toDelete.totalAmount,
                                paidById = toDelete.paidById,
                                splits = toDelete.splits,
                                category = toDelete.category,
                                groupId = toDelete.groupId,
                                notes = toDelete.notes
                            )
                        }
                    } else {
                        snackbarHostState.showSnackbar(
                            message = "Failed to delete expense: ${result.exceptionOrNull()?.message ?: "Unknown error"}",
                            duration = SnackbarDuration.Long
                        )
                    }
                }
            }
        )
    }

    // Add Friend Dialog
    // Add Friend Dialog (Email-based Multi-Tenant Friend Discovery)
    if (showAddFriendDialog) {
        AlertDialog(
            onDismissRequest = {
                showAddFriendDialog = false
                addFriendError = null
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = SplitwiseTeal,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add a Friend", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        text = "Enter your friend's email address. If they already use Splitwise, they will be linked instantly. If not, they can see shared expenses as soon as they sign up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = newFriendEmail,
                        onValueChange = {
                            newFriendEmail = it
                            addFriendError = null
                        },
                        label = { Text("Friend's Email *") },
                        placeholder = { Text("friend@example.com") },
                        singleLine = true,
                        isError = addFriendError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newFriendName,
                        onValueChange = {
                            newFriendName = it
                            addFriendError = null
                        },
                        label = { Text("Friend's Name (optional)") },
                        placeholder = { Text("Used if friend hasn't signed up yet") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (addFriendError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = addFriendError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isAddingFriend,
                    onClick = {
                        val email = newFriendEmail.trim()
                        if (email.isBlank()) {
                            addFriendError = "Please enter an email address"
                        } else {
                            scope.launch {
                                isAddingFriend = true
                                val result = viewModel.addFriendByEmail(email, newFriendName.trim())
                                isAddingFriend = false
                                when (result) {
                                    is com.example.splitwise.data.AddFriendResult.Success -> {
                                        newFriendName = ""
                                        newFriendEmail = ""
                                        addFriendError = null
                                        showAddFriendDialog = false
                                    }
                                    is com.example.splitwise.data.AddFriendResult.AlreadyFriends -> {
                                        addFriendError = "${result.friend.name} is already in your friends list"
                                    }
                                    is com.example.splitwise.data.AddFriendResult.CannotAddSelf -> {
                                        addFriendError = "You cannot add yourself as a friend"
                                    }
                                    is com.example.splitwise.data.AddFriendResult.InvalidEmail -> {
                                        addFriendError = "Please enter a valid email address (e.g. friend@example.com)"
                                    }
                                    is com.example.splitwise.data.AddFriendResult.Error -> {
                                        addFriendError = result.message
                                    }
                                }
                            }
                        }
                    }
                ) {
                    if (isAddingFriend) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Add Friend")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddFriendDialog = false
                        addFriendError = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // User Profile Dialog (Secure Multi-Tenant Profile & Sign Out)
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
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "🔒 Protected by Security Rules",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Your financial ledger is protected by Firestore Security Rules. Only you, your friends, and co-members of your groups can access shared expenses. Friends can find and split with you using: ${currentUser.email}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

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
