package com.example.splitwise.ui.settlement

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.getString
import com.example.splitwise.data.firebase.userMessage
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.m8_waiting_to_sync
import com.example.splitwise.resources.name_you
import com.example.splitwise.resources.pay_char_count
import com.example.splitwise.resources.sdetail_back
import com.example.splitwise.resources.sdetail_date
import com.example.splitwise.resources.sdetail_direct
import com.example.splitwise.resources.sdetail_in_group
import com.example.splitwise.resources.sdetail_more_options
import com.example.splitwise.resources.sdetail_note
import com.example.splitwise.resources.sdetail_paid
import com.example.splitwise.resources.sdetail_paid_you
import com.example.splitwise.resources.sdetail_reason
import com.example.splitwise.resources.sdetail_reason_error
import com.example.splitwise.resources.sdetail_reason_value
import com.example.splitwise.resources.sdetail_recorded_by
import com.example.splitwise.resources.sdetail_reverse
import com.example.splitwise.resources.sdetail_reverse_body_paid_you
import com.example.splitwise.resources.sdetail_reverse_body_you_paid
import com.example.splitwise.resources.sdetail_reverse_confirm
import com.example.splitwise.resources.sdetail_reverse_failed
import com.example.splitwise.resources.sdetail_reverse_label
import com.example.splitwise.resources.sdetail_reverse_title
import com.example.splitwise.resources.sdetail_someone
import com.example.splitwise.resources.sdetail_status_reversal
import com.example.splitwise.resources.sdetail_status_reversal_unknown
import com.example.splitwise.resources.sdetail_status_reversed
import com.example.splitwise.resources.sdetail_title
import com.example.splitwise.resources.sdetail_unavailable_body
import com.example.splitwise.resources.sdetail_unavailable_title
import com.example.splitwise.resources.sdetail_view_original
import com.example.splitwise.resources.sdetail_view_reversal
import com.example.splitwise.resources.sdetail_you_paid
import com.example.splitwise.resources.srow_reversal
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.theme.smallCurrency
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.ErrorState
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.composer.FieldError
import com.example.splitwise.ui.expense.money
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.main.GlassIconButton
import com.example.splitwise.ui.main.GlassMenu
import com.example.splitwise.ui.main.GlassMenuItem
import com.example.splitwise.ui.main.GlassTopAppBar
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import com.example.splitwise.ui.main.glassMenuAnchor
import com.example.splitwise.ui.main.rememberGlassMenuAnchor
import com.example.splitwise.ui.sync.LocalPendingIds
import com.example.splitwise.ui.sync.PendingLabel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

/**
 * Who paid whom, how much, where, when, the note and who recorded it, plus the reversal status and
 * links. Payer or recipient can reverse an un-reversed payment with a reason (UC-09), from the ⋮ menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettlementDetailScreen(
    settlementId: String,
    viewModel: SplitwiseViewModel,
    onOpenSettlement: (String) -> Unit,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val me = uiState.currentUser
    val settlement = uiState.allSettlements.find { it.id == settlementId }

    var menuOpen by remember { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(Res.string.sdetail_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.sdetail_back))
                },
                actions = {
                    // Reversing is the only action, so there's no menu for who can't reverse.
                    if (settlement != null && me != null && viewModel.canReverse(settlement)) {
                        val reverseLabel = stringResource(Res.string.sdetail_reverse_label, Formatters.money(settlement.amount))
                        val moreLabel = stringResource(Res.string.sdetail_more_options)
                        val menuAnchor = rememberGlassMenuAnchor()
                        Box {
                            GlassIconButton(
                                onClick = { menuOpen = true },
                                icon = Icons.Default.MoreVert,
                                contentDescription = moreLabel,
                                modifier = Modifier.glassMenuAnchor(menuAnchor),
                            )
                            GlassMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, anchor = menuAnchor, title = moreLabel) {
                                GlassMenuItem(
                                    text = stringResource(Res.string.sdetail_reverse),
                                    onClick = { menuOpen = false; confirming = true },
                                    modifier = Modifier.semantics { contentDescription = reverseLabel },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        val sync = syncState
        when {
            settlement != null && me != null -> SettlementDetailContent(
                settlement = settlement,
                meId = me.id,
                viewModel = viewModel,
                onOpenSettlement = onOpenSettlement,
                confirming = confirming,
                onDismissConfirm = { confirming = false },
                // Scrolls under the glass top bar and clear of the tab pill.
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(topBarHaze)
                    .verticalScroll(scroll)
                    .padding(padding)
                    .padding(bottom = LocalBottomGlassPadding.current),
            )
            !uiState.isLoaded || sync == SyncState.Loading -> LoadingState(modifier)
            sync is SyncState.Failed && !sync.permissionDenied -> ErrorState(sync.message, viewModel::retrySync, modifier)
            else -> Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.sdetail_unavailable_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(Res.string.sdetail_unavailable_body), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onBack, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(Res.string.sdetail_back)) }
            }
        }
    }
}

/** [confirming]: the reverse dialog is open (the top bar's menu opens it); [onDismissConfirm] closes it. */
@Composable
private fun SettlementDetailContent(
    settlement: Settlement,
    meId: String,
    viewModel: SplitwiseViewModel,
    onOpenSettlement: (String) -> Unit,
    confirming: Boolean,
    onDismissConfirm: () -> Unit,
    modifier: Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val someone = stringResource(Res.string.sdetail_someone)
    val you = stringResource(Res.string.name_you)
    val known = remember(uiState) { uiState.displayMembers.associateBy { it.id } }
    val nameOf: (String) -> String = { known[it]?.name ?: someone }
    val amount = Formatters.money(settlement.amount)
    val reversal = uiState.allSettlements.find { it.id == SettlementPolicy.reversalId(settlement.id) }
    val original = settlement.reversalOf?.let { id -> uiState.allSettlements.find { it.id == id } }
    val pending = LocalPendingIds.current

    var reason by rememberSaveable { mutableStateOf("") }
    var reasonError by rememberSaveable { mutableStateOf(false) }
    var reverseError by rememberSaveable { mutableStateOf<String?>(null) }
    var reversing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val who = when (meId) {
            settlement.fromMemberId -> stringResource(Res.string.sdetail_you_paid, nameOf(settlement.toMemberId))
            settlement.toMemberId -> stringResource(Res.string.sdetail_paid_you, nameOf(settlement.fromMemberId))
            else -> stringResource(Res.string.sdetail_paid, nameOf(settlement.fromMemberId), nameOf(settlement.toMemberId))
        }
        val groupName = settlement.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }
        val line = settlement.groupId?.let { lineColorFor(it).fill } ?: MaterialTheme.colorScheme.primary
        // A reversed payment no longer counts: its figure and route are struck through.
        val struck = reversal != null
        // The signage panel, as on Record payment: where, who paid whom and how much, the route on the line, when.
        PaymentPanel {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContextChip(
                        settlement.groupId,
                        if (settlement.groupId != null) stringResource(Res.string.sdetail_in_group, groupName ?: someone) else stringResource(Res.string.sdetail_direct),
                        groupName,
                        Modifier.weight(1f, fill = false),
                    )
                    when {
                        reversal != null -> StatusCapsule(stringResource(Res.string.sdetail_status_reversed))
                        settlement.reversalOf != null -> StatusCapsule(stringResource(Res.string.srow_reversal))
                    }
                }
                Column {
                    Text(who, style = MaterialTheme.typography.titleLarge, color = PanelText, modifier = Modifier.semantics { heading() })
                    Text(
                        smallCurrency(amount),
                        style = MaterialTheme.typography.displaySmall.money(),
                        color = if (struck) PanelMuted else PanelText,
                        textDecoration = if (struck) TextDecoration.LineThrough else null,
                    )
                }
                StationPair(
                    from = if (settlement.fromMemberId == meId) you else nameOf(settlement.fromMemberId),
                    to = if (settlement.toMemberId == meId) you else nameOf(settlement.toMemberId),
                    lineColor = line,
                    struck = struck,
                    toPending = settlement.id in pending,
                    textColor = PanelText,
                    mutedColor = PanelMuted,
                )
                Text(stringResource(Res.string.sdetail_date, Formatters.shortDate(settlement.timestamp)), style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
            }
        }
        PendingLabel(settlement.id) // M8
        FieldError(reverseError)

        // The details, grouped like Account's rows: the reversal with its reason and a link to the other payment,
        // the note, who recorded it.
        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow)) {
            if (reversal != null) {
                DetailRow(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.sdetail_reason_value, reversal.reason))
                DetailRow(
                    Icons.AutoMirrored.Outlined.Undo,
                    stringResource(Res.string.sdetail_view_reversal),
                    supporting = if (reversal.id in pending) stringResource(Res.string.m8_waiting_to_sync) else null,
                ) { onOpenSettlement(reversal.id) }
            }
            if (settlement.reversalOf != null) {
                DetailRow(
                    Icons.AutoMirrored.Outlined.Undo,
                    original?.let { stringResource(Res.string.sdetail_status_reversal, Formatters.shortDate(it.timestamp)) }
                        ?: stringResource(Res.string.sdetail_status_reversal_unknown),
                )
                DetailRow(Icons.Outlined.ChatBubbleOutline, stringResource(Res.string.sdetail_reason_value, settlement.reason))
                if (original != null) DetailRow(Icons.Outlined.Payments, stringResource(Res.string.sdetail_view_original)) { onOpenSettlement(original.id) }
            }
            if (settlement.note.isNotBlank()) {
                DetailRow(Icons.AutoMirrored.Outlined.Notes, settlement.note, overline = stringResource(Res.string.sdetail_note))
            }
            DetailRow(
                Icons.Outlined.Person,
                stringResource(Res.string.sdetail_recorded_by, if (settlement.createdBy == meId) you else nameOf(settlement.createdBy)),
                divider = false,
            )
        }
    }

    if (confirming) {
        val youPaid = settlement.fromMemberId == meId
        val other = nameOf(if (youPaid) settlement.toMemberId else settlement.fromMemberId)
        AlertDialog(
            onDismissRequest = { if (!reversing) onDismissConfirm() },
            title = { Text(stringResource(Res.string.sdetail_reverse_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(
                            if (youPaid) Res.string.sdetail_reverse_body_you_paid else Res.string.sdetail_reverse_body_paid_you,
                            amount, other,
                        ),
                    )
                    val errorText = if (reasonError) stringResource(Res.string.sdetail_reason_error) else null
                    OutlinedTextField(
                        value = reason,
                        onValueChange = {
                            if (it.length <= SettlementPolicy.MAX_REASON_LENGTH) reason = it
                            reasonError = false
                        },
                        label = { Text(stringResource(Res.string.sdetail_reason)) },
                        isError = errorText != null,
                        supportingText = { Text(errorText ?: stringResource(Res.string.pay_char_count, Formatters.count(reason.length), Formatters.count(SettlementPolicy.MAX_REASON_LENGTH))) },
                        modifier = Modifier.fillMaxWidth().semantics { errorText?.let { error(it) } },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !reversing,
                    onClick = {
                        if (reason.isBlank()) {
                            reasonError = true
                            return@TextButton
                        }
                        reversing = true
                        scope.launch {
                            val result = viewModel.reverseSettlement(settlement.id, reason)
                            reversing = false
                            onDismissConfirm()
                            reverseError = result.exceptionOrNull()?.let { it.userMessage ?: getString(Res.string.sdetail_reverse_failed) }
                            if (result.isSuccess) reason = ""
                        }
                    },
                ) { Text(stringResource(Res.string.sdetail_reverse_confirm)) }
            },
            dismissButton = {
                TextButton(enabled = !reversing, onClick = onDismissConfirm) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }
}

/** "Reversed" / "Reversal" on the ink: a solid pill, so it reads as a status and not as a second place like the chip. */
@Composable
private fun StatusCapsule(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Ink, // 8.8:1 on PanelMuted
        modifier = Modifier.background(PanelMuted, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** One fact in the details card, in Account's row style; a link row ends in a chevron. Read as one by TalkBack. */
@Composable
private fun DetailRow(
    icon: ImageVector,
    text: String,
    overline: String? = null,
    supporting: String? = null,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(text) },
        overlineContent = overline?.let { { Text(it) } },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = onClick?.let {
            { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {}),
    )
    if (divider) HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
