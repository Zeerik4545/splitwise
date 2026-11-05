package com.example.splitwise.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_cancel
import com.example.splitwise.resources.pay_in_group
import com.example.splitwise.resources.pcheck_dialog_body
import com.example.splitwise.resources.pcheck_dialog_title
import com.example.splitwise.resources.pcheck_looks_right
import com.example.splitwise.resources.pcheck_not_received
import com.example.splitwise.resources.pcheck_recorded
import com.example.splitwise.resources.sdetail_someone
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.ui.components.AvatarBadge
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.platform.StringSetStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Payments the user confirmed with "Looks right", so Next actions stops asking. Kept on this device only:
 * ponytail: another phone asks once more; move to the user's doc if that ever annoys anyone.
 */
class ConfirmedPayments(private val store: StringSetStore) {
    private val _ids = MutableStateFlow(store.get())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun confirm(id: String) {
        _ids.value += id
        store.put(_ids.value)
    }

    companion object {
        /** The "settings" store's key ([com.example.splitwise.ui.platform.rememberStringSetStore]). */
        const val KEY = "confirmed_payments"
    }
}

/**
 * Next actions row for a payment the other person recorded: "Sara Malik recorded paying you PKR 411.00",
 * where and when, then "Not received" (reverses it, after [NotReceivedDialog]) or "Looks right".
 */
@Composable
internal fun PaymentCheckRow(
    settlement: Settlement,
    payer: Member?,
    groupName: String?,
    onLooksRight: () -> Unit,
    onNotReceived: () -> Unit,
) {
    val name = payer?.name ?: stringResource(Res.string.sdetail_someone)
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        payer?.let { Box(Modifier.clearAndSetSemantics {}) { AvatarBadge(initials = it.initials, colorHex = it.avatarColorHex, size = 40.dp) } }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.pcheck_recorded, name), style = MaterialTheme.typography.bodyMedium)
            Text(
                Formatters.money(settlement.amount),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularFigures),
                color = OwedGreen,
            )
            Text(
                listOfNotNull(groupName?.let { stringResource(Res.string.pay_in_group, it) }, Formatters.shortDate(settlement.timestamp)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onNotReceived, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(Res.string.pcheck_not_received))
                }
                FilledTonalButton(onClick = onLooksRight, shape = MaterialTheme.shapes.small) { Text(stringResource(Res.string.pcheck_looks_right)) }
            }
        }
    }
}

/** "Mark as not received?": confirming reverses the payment with "Not received" as the reason. */
@Composable
internal fun NotReceivedDialog(settlement: Settlement, payerName: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.pcheck_dialog_title)) },
        text = { Text(stringResource(Res.string.pcheck_dialog_body, payerName, Formatters.money(settlement.amount))) },
        confirmButton = {
            Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text(stringResource(Res.string.pcheck_not_received))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
