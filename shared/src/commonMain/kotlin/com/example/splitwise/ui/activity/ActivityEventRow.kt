package com.example.splitwise.ui.activity

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.activity_close
import com.example.splitwise.resources.activity_deleted_body
import com.example.splitwise.resources.activity_deleted_title
import com.example.splitwise.resources.activity_event_added
import com.example.splitwise.resources.activity_event_deleted
import com.example.splitwise.resources.activity_event_edited
import com.example.splitwise.resources.activity_event_payment_by
import com.example.splitwise.resources.activity_event_payment_title
import com.example.splitwise.resources.activity_status_deleted
import com.example.splitwise.resources.activity_status_edited
import com.example.splitwise.resources.activity_status_reversed
import com.example.splitwise.resources.ecomp_personal_hint
import com.example.splitwise.resources.group_activity_created
import com.example.splitwise.resources.group_activity_guest_added
import com.example.splitwise.resources.group_activity_joined
import com.example.splitwise.resources.group_activity_joined_invite
import com.example.splitwise.resources.group_activity_joined_link
import com.example.splitwise.resources.group_activity_left
import com.example.splitwise.resources.group_activity_member_added
import com.example.splitwise.resources.group_activity_recategorized
import com.example.splitwise.resources.group_activity_removed
import com.example.splitwise.resources.group_activity_renamed
import com.example.splitwise.resources.group_activity_renamed_recategorized
import com.example.splitwise.resources.name_someone
import com.example.splitwise.resources.name_you
import com.example.splitwise.resources.name_you_object
import com.example.splitwise.resources.srow_reversal
import com.example.splitwise.data.model.GroupCategory
import com.example.splitwise.data.model.GroupEvent
import com.example.splitwise.data.model.GroupEventType
import com.example.splitwise.domain.activity.ActivityEvent
import com.example.splitwise.domain.activity.ActivityStatus
import com.example.splitwise.domain.activity.EventInfo
import com.example.splitwise.domain.ledger.balanceRoute
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.ui.GroupUiModel
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.LocalPendingIds
import com.example.splitwise.ui.sync.PendingLabel

/** Every event the signed-in user can see, newest first. */
fun SplitwiseUiState.activityEvents(): List<ActivityEvent> = com.example.splitwise.domain.activity.buildActivityEvents(
    expenses = allExpenses,
    deleted = allDeletedExpenses,
    settlements = allSettlements,
    people = displayMembers,
    groups = groups.map { it.group },
    reversedSettlementIds = allSettlements.mapNotNullTo(mutableSetOf()) { it.reversalOf }, // M6
    groupEvents = groups.flatMap { it.events },
)

/** One group's log as timeline events (plus "created" for groups older than the log), newest first. */
fun GroupUiModel.activityEvents(): List<ActivityEvent> = com.example.splitwise.domain.activity.buildActivityEvents(
    expenses = emptyList(), deleted = emptyList(), settlements = emptyList(), people = members, groups = listOf(group), groupEvents = events,
)

/** "Hamza created Team Office", "You joined Team Office with a link", "Hamza removed you", ... */
@Composable
internal fun groupSentence(e: GroupEvent, info: EventInfo, currentUserId: String): String {
    val actor = personName(e.actorId, info, currentUserId)
    val group = info.groupName.orEmpty()
    val subject = when (e.subjectId) {
        currentUserId -> stringResource(Res.string.name_you_object)
        null -> stringResource(Res.string.name_someone)
        else -> info.participantNames[e.subjectId] ?: stringResource(Res.string.name_someone)
    }
    return when (e.type) {
        GroupEventType.GROUP_CREATED -> stringResource(Res.string.group_activity_created, actor, group)
        GroupEventType.MEMBER_JOINED -> when (e.details[GroupEvent.VIA]) {
            GroupEvent.VIA_LINK -> stringResource(Res.string.group_activity_joined_link, actor, group)
            GroupEvent.VIA_INVITE -> stringResource(Res.string.group_activity_joined_invite, actor, group)
            else -> stringResource(Res.string.group_activity_joined, actor, group)
        }
        GroupEventType.MEMBER_LEFT -> stringResource(Res.string.group_activity_left, actor, group)
        GroupEventType.MEMBER_REMOVED -> stringResource(Res.string.group_activity_removed, actor, subject)
        GroupEventType.MEMBER_ADDED -> stringResource(Res.string.group_activity_member_added, actor, subject)
        GroupEventType.GUEST_ADDED -> stringResource(Res.string.group_activity_guest_added, actor, subject)
        GroupEventType.GROUP_UPDATED -> {
            val oldName = e.details[GroupEvent.OLD_NAME] ?: group
            val newName = e.details[GroupEvent.NEW_NAME]
            val category = e.details[GroupEvent.NEW_CATEGORY]?.let { GroupCategory.of(it)?.displayName ?: it }
            when {
                newName != null && category != null ->
                    stringResource(Res.string.group_activity_renamed_recategorized, actor, oldName, newName, category)
                newName != null -> stringResource(Res.string.group_activity_renamed, actor, oldName, newName)
                else -> stringResource(Res.string.group_activity_recategorized, actor, group, category.orEmpty())
            }
        }
    }
}

internal fun groupEventIcon(type: GroupEventType): ImageVector = when (type) {
    GroupEventType.GROUP_CREATED -> Icons.Outlined.GroupAdd
    GroupEventType.MEMBER_JOINED, GroupEventType.MEMBER_ADDED -> Icons.Outlined.PersonAdd
    GroupEventType.MEMBER_LEFT -> Icons.AutoMirrored.Outlined.Logout
    GroupEventType.MEMBER_REMOVED -> Icons.Outlined.PersonRemove
    GroupEventType.GUEST_ADDED -> Icons.Outlined.PersonAddAlt
    GroupEventType.GROUP_UPDATED -> Icons.Outlined.Edit
}

/** "You" for the signed-in user, else the resolved name. */
@Composable
internal fun personName(id: String, info: EventInfo, currentUserId: String): String = when {
    id == currentUserId -> stringResource(Res.string.name_you)
    else -> info.participantNames[id] ?: info.actorName.takeIf { id == info.actorId } ?: stringResource(Res.string.name_someone)
}

@Composable
internal fun statusLabel(status: ActivityStatus): String? = when (status) {
    ActivityStatus.NONE -> null
    ActivityStatus.EDITED -> stringResource(Res.string.activity_status_edited)
    ActivityStatus.DELETED -> stringResource(Res.string.activity_status_deleted)
    ActivityStatus.REVERSED -> stringResource(Res.string.activity_status_reversed)
    ActivityStatus.REVERSAL -> stringResource(Res.string.srow_reversal)
}

/**
 * One timeline row, shared by Activity, Overview and Search. [onClick] null = not openable (payments have
 * no detail yet). [showDate] adds the date to the subtitle where there's no day header above it.
 */
@Composable
fun ActivityEventRow(
    event: ActivityEvent,
    currentUserId: String,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    onClick: (() -> Unit)? = null,
) = TimelineRow(event, currentUserId, modifier, showDate, onClick)

private val RowPadding = 12.dp
private val StationColumn = 24.dp
private val Gap = 12.dp

/**
 * A stop on the timetable: a station in its group's line colour (neutral for non-group items), the title,
 * who did it and where, and the amount. Filled station = confirmed, ring = waiting to sync, grey = deleted
 * or reversed. [trackAbove]/[trackBelow] join the station to its neighbours on one continuous track;
 * [dividerAbove] draws a divider inset past the track, so the track stays unbroken.
 */
@Composable
internal fun TimelineRow(
    event: ActivityEvent,
    currentUserId: String,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
    onClick: (() -> Unit)? = null,
    trackAbove: Boolean = false,
    trackBelow: Boolean = false,
    dividerAbove: Boolean = false,
) {
    val info = event.info
    val actor = personName(info.actorId, info, currentUserId)
    val (title, verb) = when (event) {
        is ActivityEvent.SettlementRecorded -> {
            val from = personName(event.settlement.fromMemberId, info, currentUserId)
            // Object position: "David Kim paid you", not "paid You".
            val to = if (event.settlement.toMemberId == currentUserId) stringResource(Res.string.name_you_object)
            else personName(event.settlement.toMemberId, info, currentUserId)
            stringResource(Res.string.activity_event_payment_title, from, to) to stringResource(Res.string.activity_event_payment_by, actor)
        }
        is ActivityEvent.ExpenseAdded -> info.title to stringResource(Res.string.activity_event_added, actor)
        is ActivityEvent.ExpenseEdited -> info.title to stringResource(Res.string.activity_event_edited, actor)
        is ActivityEvent.ExpenseDeleted -> info.title to stringResource(Res.string.activity_event_deleted, actor)
        is ActivityEvent.GroupChanged -> groupSentence(event.event, info, currentUserId) to null
    }
    // A personal expense ("Just me") says so where a group expense names its group.
    val personal = event !is ActivityEvent.SettlementRecorded && event !is ActivityEvent.GroupChanged &&
        info.groupId == null && info.participantIds.toSet() == setOf(currentUserId)
    val where = info.groupName ?: stringResource(Res.string.ecomp_personal_hint).takeIf { personal }
    val subtitle = listOfNotNull(verb, where, if (showDate) Formatters.shortDate(info.timestamp).replace(' ', ' ') else null) // keep "Oct 21" on one line
        .joinToString(" • ")
    val status = statusLabel(event.status)
    val inactive = event.status == ActivityStatus.DELETED || event.status == ActivityStatus.REVERSED
    val pending = event.id in LocalPendingIds.current
    val colors = MaterialTheme.colorScheme
    val icon = (event as? ActivityEvent.GroupChanged)?.let { groupEventIcon(it.event.type) }

    val station = when {
        inactive -> colors.onSurfaceVariant.copy(alpha = 0.38f) // greyed, yet distinct from the track in both themes
        info.groupId != null -> lineColorFor(info.groupId!!).fill
        else -> colors.outline
    }
    val track = colors.outlineVariant
    val ground = colors.surface
    val titleStyle = MaterialTheme.typography.titleMedium
    val density = LocalDensity.current
    // The station sits on the title's first line at any font scale.
    val stationY = with(density) { RowPadding.toPx() + titleStyle.lineHeight.toPx() / 2 }
    val stacked = density.fontScale >= 1.5f // large font: amounts move under the text instead of squeezing it

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = title, onClick = onClick) else Modifier)
            .drawBehind {
                val rtl = layoutDirection == LayoutDirection.Rtl
                fun x(v: Float) = if (rtl) size.width - v else v
                val cx = x(StationColumn.toPx() / 2)
                if (dividerAbove) {
                    drawLine(track, Offset(x((StationColumn + Gap).toPx()), 0f), Offset(x(size.width), 0f), strokeWidth = 1.dp.toPx())
                }
                if (trackAbove || trackBelow) {
                    val top = if (trackAbove) 0f else stationY
                    val bottom = if (trackBelow) size.height else stationY
                    drawLine(track, Offset(cx, top), Offset(cx, bottom), strokeWidth = 4.dp.toPx())
                }
                val r = 7.dp.toPx()
                val c = Offset(cx, stationY)
                drawCircle(ground, radius = r + 2.dp.toPx(), center = c) // a little air between station and track
                when {
                    icon != null -> Unit // the icon is the station
                    pending -> drawCircle(station, radius = r - 1.5.dp.toPx(), center = c, style = Stroke(3.dp.toPx()))
                    else -> drawCircle(station, radius = r, center = c)
                }
            }
            .padding(vertical = RowPadding),
        horizontalArrangement = Arrangement.spacedBy(Gap),
    ) {
        if (icon != null) {
            // Centred on the title's first line, where the station would be. Decorative: the sentence says it.
            Box(Modifier.width(StationColumn).height(with(density) { titleStyle.lineHeight.toDp() }), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = station, modifier = Modifier.size(18.dp))
            }
        } else {
            Spacer(Modifier.width(StationColumn))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = titleStyle,
                color = if (inactive) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (event.status == ActivityStatus.DELETED) TextDecoration.LineThrough else null,
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (status != null || pending) {
                Row(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (status != null) StatusTag(status, outlined = event.status != ActivityStatus.EDITED)
                    PendingLabel(event.id) // M8: "Waiting to sync" until the server acknowledges it
                }
            }
            if (stacked) Amounts(event, currentUserId, inactive, Alignment.Start, Modifier.padding(top = 4.dp))
        }
        if (!stacked) Amounts(event, currentUserId, inactive, Alignment.End)
    }
}

/** The record's amount and, under it, what it did to the user's balance (+ owed more, − owe more), if anything. */
@Composable
private fun Amounts(event: ActivityEvent, currentUserId: String, inactive: Boolean, align: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val amount = event.info.amount ?: return // group events move no money
    Column(modifier, horizontalAlignment = align) {
        Text(
            Formatters.money(amount),
            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = if (inactive) muted else MaterialTheme.colorScheme.onSurface,
        )
        val delta = balanceDelta(event, currentUserId) ?: return@Column
        Text(
            if (delta.isPositive) "+" + Formatters.money(delta) else Formatters.money(delta),
            // Ltr: a leading sign would otherwise land after the number in RTL layouts.
            style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
            color = when {
                inactive -> muted
                delta.isPositive -> OwedGreen
                else -> OwesOrange
            },
        )
    }
}

/** The balance-route rule for one record: paid minus share for an expense, + paid / − received for a payment. Null if it moves nothing. */
private fun balanceDelta(event: ActivityEvent, userId: String): Money? {
    val currency = event.info.amount?.currency ?: return null
    val stops = when (event) {
        is ActivityEvent.SettlementRecorded -> balanceRoute(emptyList(), listOf(event.settlement), userId, currency)
        is ActivityEvent.ExpenseAdded -> balanceRoute(listOf(event.expense), emptyList(), userId, currency)
        is ActivityEvent.ExpenseEdited -> balanceRoute(listOf(event.expense), emptyList(), userId, currency)
        is ActivityEvent.ExpenseDeleted, is ActivityEvent.GroupChanged -> emptyList() // no (longer) part of balances
    }
    return stops.singleOrNull()?.delta
}

/** "Edited" as quiet text; deleted, reversed and reversal as an outlined tag. */
@Composable
private fun StatusTag(text: String, outlined: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (outlined) {
            Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        } else Modifier,
    )
}

/** Read-only info for a deleted expense (it has no detail screen or edit flow). */
@Composable
fun DeletedExpenseDialog(event: ActivityEvent.ExpenseDeleted, currentUserId: String, onDismiss: () -> Unit) {
    val info = event.info
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.activity_deleted_title)) },
        text = {
            Text(
                stringResource(
                    Res.string.activity_deleted_body,
                    info.title, Formatters.money(event.expense.total), personName(info.actorId, info, currentUserId),
                    Formatters.dateTime(info.timestamp),
                ),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.activity_close)) } },
    )
}
