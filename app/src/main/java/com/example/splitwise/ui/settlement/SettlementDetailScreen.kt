package com.example.splitwise.ui.settlement

import com.example.splitwise.ui.main.GlassIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.splitwise.ui.main.GlassTopAppBar
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.ui.sync.PendingLabel
import com.example.splitwise.ui.sync.LocalPendingIds
import com.example.splitwise.theme.lineColorFor
import com.example.splitwise.R
import com.example.splitwise.data.SyncState
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.domain.ledger.SettlementPolicy
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.common.ErrorState
import com.example.splitwise.ui.common.LoadingState
import com.example.splitwise.ui.expense.composer.FieldError
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/**
 * Who paid whom, how much, where, when, the note and who recorded it, plus the reversal status and
 * links. Payer or recipient can reverse an un-reversed payment with a reason (UC-09).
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

    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(R.string.sdetail_title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.sdetail_back))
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
                Text(stringResource(R.string.sdetail_unavailable_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.sdetail_unavailable_body), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onBack, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.sdetail_back)) }
            }
        }
    }
}

@Composable
private fun SettlementDetailContent(
    settlement: Settlement,
    meId: String,
    viewModel: SplitwiseViewModel,
    onOpenSettlement: (String) -> Unit,
    modifier: Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val someone = stringResource(R.string.sdetail_someone)
    val you = stringResource(R.string.name_you)
    val known = remember(uiState) { uiState.displayMembers.associateBy { it.id } }
    val nameOf: (String) -> String = { known[it]?.name ?: someone }
    val amount = Formatters.money(settlement.amount)
    val reversal = uiState.allSettlements.find { it.id == SettlementPolicy.reversalId(settlement.id) }
    val original = settlement.reversalOf?.let { id -> uiState.allSettlements.find { it.id == id } }

    var confirming by rememberSaveable { mutableStateOf(false) }
    var reason by rememberSaveable { mutableStateOf("") }
    var reasonError by rememberSaveable { mutableStateOf(false) }
    var reverseError by rememberSaveable { mutableStateOf<String?>(null) }
    var reversing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    Column(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val who = when (meId) {
            settlement.fromMemberId -> stringResource(R.string.sdetail_you_paid, nameOf(settlement.toMemberId))
            settlement.toMemberId -> stringResource(R.string.sdetail_paid_you, nameOf(settlement.fromMemberId))
            else -> stringResource(R.string.sdetail_paid, nameOf(settlement.fromMemberId), nameOf(settlement.toMemberId))
        }
        val groupName = settlement.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }
        PaymentPanel(amount) {
            Text(who, style = MaterialTheme.typography.titleLarge, color = PanelText, modifier = Modifier.semantics { heading() })
            Text(
                if (settlement.groupId != null) stringResource(R.string.sdetail_in_group, groupName ?: someone) else stringResource(R.string.sdetail_direct),
                style = MaterialTheme.typography.titleSmall,
                color = PanelMuted,
            )
            Text(stringResource(R.string.sdetail_date, Formatters.shortDate(settlement.timestamp)), style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
            if (settlement.note.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.sdetail_note), style = MaterialTheme.typography.labelMedium, color = PanelMuted)
                Text(settlement.note, style = MaterialTheme.typography.bodyMedium, color = PanelText)
            }
        }
        PendingLabel(settlement.id) // M8

        // Route language: the payment and its reversal as two stations on one short line, the reversed one struck.
        val line = settlement.groupId?.let { lineColorFor(it).fill } ?: MaterialTheme.colorScheme.primary
        val pair = when {
            reversal != null -> settlement to reversal
            original != null -> original to settlement
            else -> null
        }
        pair?.let { (first, second) ->
            StationPair(
                from = stringResource(R.string.metro_pay_station_payment, Formatters.shortDate(first.timestamp)),
                to = stringResource(R.string.metro_pay_station_reversal, Formatters.shortDate(second.timestamp)),
                lineColor = line,
                fromSub = Formatters.money(first.amount),
                toSub = Formatters.money(second.amount),
                struckFrom = true,
                toPending = second.id in LocalPendingIds.current,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        // Status + links: a reversed payment and its reversal point at each other.
        if (reversal != null) {
            StatusLabel(stringResource(R.string.sdetail_status_reversed))
            Text(stringResource(R.string.sdetail_reason_value, reversal.reason), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { onOpenSettlement(reversal.id) }, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.sdetail_view_reversal))
            }
        }
        if (settlement.reversalOf != null) {
            StatusLabel(stringResource(R.string.srow_reversal))
            Text(
                original?.let { stringResource(R.string.sdetail_status_reversal, Formatters.shortDate(it.timestamp)) }
                    ?: stringResource(R.string.sdetail_status_reversal_unknown),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.sdetail_reason_value, settlement.reason), style = MaterialTheme.typography.bodyMedium)
            if (original != null) {
                OutlinedButton(onClick = { onOpenSettlement(original.id) }, shape = MaterialTheme.shapes.small, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.sdetail_view_original))
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            stringResource(R.string.sdetail_recorded_by, if (settlement.createdBy == meId) you else nameOf(settlement.createdBy)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (viewModel.canReverse(settlement)) {
            val label = stringResource(R.string.sdetail_reverse_label, amount)
            OutlinedButton(
                onClick = { confirming = true },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
            ) { Text(stringResource(R.string.sdetail_reverse)) }
        }
        FieldError(reverseError)
    }

    if (confirming) {
        val youPaid = settlement.fromMemberId == meId
        val other = nameOf(if (youPaid) settlement.toMemberId else settlement.fromMemberId)
        AlertDialog(
            onDismissRequest = { if (!reversing) confirming = false },
            title = { Text(stringResource(R.string.sdetail_reverse_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(
                            if (youPaid) R.string.sdetail_reverse_body_you_paid else R.string.sdetail_reverse_body_paid_you,
                            amount, other,
                        ),
                    )
                    val errorText = if (reasonError) stringResource(R.string.sdetail_reason_error) else null
                    OutlinedTextField(
                        value = reason,
                        onValueChange = {
                            if (it.length <= SettlementPolicy.MAX_REASON_LENGTH) reason = it
                            reasonError = false
                        },
                        label = { Text(stringResource(R.string.sdetail_reason)) },
                        isError = errorText != null,
                        supportingText = { Text(errorText ?: stringResource(R.string.pay_char_count, reason.length, SettlementPolicy.MAX_REASON_LENGTH)) },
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
                            confirming = false
                            reverseError = result.exceptionOrNull()?.let { it.message ?: resources.getString(R.string.sdetail_reverse_failed) }
                            if (result.isSuccess) reason = ""
                        }
                    },
                ) { Text(stringResource(R.string.sdetail_reverse_confirm)) }
            },
            dismissButton = {
                TextButton(enabled = !reversing, onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
