package com.example.splitwise.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.a11y_back
import com.example.splitwise.resources.add_people_share_detail
import com.example.splitwise.resources.group_currency_locked
import com.example.splitwise.resources.group_edit
import com.example.splitwise.resources.group_invite_link
import com.example.splitwise.resources.group_reset_link_detail
import com.example.splitwise.resources.group_settings
import com.example.splitwise.resources.join_reset_link
import com.example.splitwise.resources.join_share_link
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.components.LineBadge
import com.example.splitwise.ui.components.closeSwipeActionsOnOutsideTouch
import com.example.splitwise.ui.components.rememberSwipeActionsState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * A group's settings, from group detail's gear: its name and category, its members (Add people, remove, pending
 * invites), the invite link (share; reset for the owner) and leaving (deleting, for the owner). Every action goes
 * through [GroupMemberDialogs].
 * [atMembers] opens it scrolled to the members (group detail's "N people").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSettingsScreen(
    groupUi: GroupUiModel,
    memberBalances: Map<String, Money>,
    currentUserId: String,
    actions: GroupMemberActions,
    onBack: () -> Unit,
    atMembers: Boolean = false,
) {
    val group = groupUi.group
    val isOwner = group.createdBy == currentUserId
    var memberDialog by remember { mutableStateOf<MemberDialog?>(null) }
    GroupMemberDialogs(dialog = memberDialog, groupUi = groupUi, currentUserId = currentUserId, actions = actions, onDismiss = { memberDialog = null })
    val shareLink = rememberShareJoinLink(group.name, actions)
    val swipe = rememberSwipeActionsState()
    val deleteInvite = rememberDeleteInvite(actions)

    // Item 0 is the name card, so the members' header is item 1.
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = if (atMembers) 1 else 0)
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = listState.canScrollBackward,
                title = { Text(stringResource(Res.string.group_settings), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.a11y_back))
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().hazeSource(topBarHaze).closeSwipeActionsOnOutsideTouch(swipe),
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                // The last item scrolls clear of the tab pill.
                bottom = innerPadding.calculateBottomPadding() + LocalBottomGlassPadding.current + 16.dp,
            ),
        ) {
            item(key = "group") {
                SettingsCard {
                    Row(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        LineBadge(group.id, group.name, size = 48)
                        Column(Modifier.weight(1f)) {
                            Text(group.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                group.category.displayName + " · " + stringResource(Res.string.group_currency_locked, group.currency.code),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    SettingsDivider()
                    SettingsRow(Icons.Outlined.Edit, stringResource(Res.string.group_edit)) { memberDialog = MemberDialog.Edit }
                }
            }

            groupMemberItems(
                group = group,
                members = groupUi.members,
                pendingInvites = groupUi.pendingInvites,
                memberBalances = memberBalances,
                currentUserId = currentUserId,
                actions = actions,
                openDialog = { memberDialog = it },
                swipe = swipe,
                deleteInvite = deleteInvite,
            )

            item(key = "link_header") { SectionHeader(stringResource(Res.string.group_invite_link)) }
            item(key = "link") {
                SettingsCard {
                    SettingsRow(Icons.Outlined.Share, stringResource(Res.string.join_share_link), stringResource(Res.string.add_people_share_detail), onClick = shareLink)
                    if (isOwner) {
                        SettingsDivider()
                        SettingsRow(Icons.Outlined.LinkOff, stringResource(Res.string.join_reset_link), stringResource(Res.string.group_reset_link_detail)) {
                            memberDialog = MemberDialog.ResetLink
                        }
                    }
                }
            }

            item(key = "exit") { ExitGroupButton(isOwner, actions, openDialog = { memberDialog = it }, Modifier.padding(top = 24.dp)) }
        }
    }
}

/** Rows grouped on one rounded card, as on Account. */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}

@Composable
private fun SettingsDivider() = HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** One action on a [SettingsCard], in Account's row style: icon, label (and a line on what it does), chevron. */
@Composable
private fun SettingsRow(icon: ImageVector, label: String, supporting: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onClick),
    )
}
