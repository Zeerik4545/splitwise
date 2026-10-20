package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.FriendUiModel
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.common.EmptyState
import com.example.splitwise.ui.common.SyncStateContainer
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.components.GroupItemCard
import com.example.splitwise.ui.format.Formatters

@Composable
fun GroupsAndPeopleScreen(
    uiState: SplitwiseUiState,
    syncState: SyncState,
    onRetry: () -> Unit,
    onGroupClick: (String) -> Unit,
    onPersonClick: (String) -> Unit,
    openDialog: (ShellDialog) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 = Groups, 1 = People
    var segment by rememberSaveable { mutableIntStateOf(0) }
    val segments = listOf(R.string.groups_segment, R.string.people_segment)
    val showingGroups = segment == 0

    Column(modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            segments.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = segment == index,
                    onClick = { segment = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = segments.size),
                ) { Text(stringResource(label)) }
            }
        }

        val newGroup = { openDialog(ShellDialog.CreateGroup) }
        val addFriend = { openDialog(ShellDialog.AddFriend) }
        SyncStateContainer(
            syncState = syncState,
            isEmpty = if (showingGroups) uiState.groups.isEmpty() else uiState.friends.isEmpty(),
            onRetry = onRetry,
            empty = {
                if (showingGroups) {
                    EmptyState(
                        title = stringResource(R.string.groups_empty_title),
                        body = stringResource(R.string.groups_empty_body),
                        actionLabel = stringResource(R.string.groups_new),
                        onAction = newGroup,
                    )
                } else {
                    EmptyState(
                        title = stringResource(R.string.people_empty_title),
                        body = stringResource(R.string.people_empty_body),
                        actionLabel = stringResource(R.string.people_add),
                        onAction = addFriend,
                    )
                }
            },
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = FabClearance,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (showingGroups) {
                    item { HeaderAction(stringResource(R.string.groups_new), newGroup) }
                    items(uiState.groups, key = { it.group.id }) { groupUi ->
                        GroupItemCard(groupUi = groupUi, onClick = { onGroupClick(groupUi.group.id) })
                    }
                } else {
                    item { HeaderAction(stringResource(R.string.people_add), addFriend) }
                    friendRows(uiState.friends, onPersonClick)
                }
            }
        }
    }
}

@Composable
private fun HeaderAction(label: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
            Text(label)
        }
    }
}

private fun LazyListScope.friendRows(friends: List<FriendUiModel>, onPersonClick: (String) -> Unit) {
    items(friends, key = { it.member.id }) { friendUi ->
        val friend = friendUi.member
        val balances = friendUi.balancesWithUser
        Card(
            onClick = { onPersonClick(friend.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarBadge(initials = friend.initials, colorHex = friend.avatarColorHex, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = friend.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (friend.email.isNotBlank()) {
                        Text(
                            text = friend.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (balances.isEmpty()) {
                    Text(
                        text = stringResource(R.string.people_settled),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // One label per currency; never summed across currencies.
                    Column(horizontalAlignment = Alignment.End) {
                        balances.forEach { bal ->
                            if (bal.isPositive) {
                                BalanceLabel(stringResource(R.string.people_owes_you), Formatters.money(bal), OwedGreen)
                            } else {
                                BalanceLabel(stringResource(R.string.people_you_owe), Formatters.money(-bal), OwesOrange)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceLabel(label: String, amount: String, color: Color) {
    Column(horizontalAlignment = Alignment.End) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = color)
        Text(text = amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}
