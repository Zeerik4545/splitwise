package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.model.Settlement
import com.example.splitwise.R
import com.example.splitwise.data.newId
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.Money
import com.example.splitwise.domain.money.MoneyParseResult
import com.example.splitwise.domain.money.MoneyParser
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.ui.components.PickerField
import com.example.splitwise.ui.components.PickerOption
import com.example.splitwise.ui.components.SearchablePickerDialog
import com.example.splitwise.ui.components.messageRes
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Context-Safe Settlement Dialog (UX-05, MF-14).
 * Scopes payer and recipient strictly to active group/friend context.
 * Displays current debt, supports 1-tap exact full debt settlement,
 * provides real-time remaining balance preview, and blocks overpayment.
 * Amounts are [Money] in the debt's currency; with debts in several currencies the user picks one.
 */
@Composable
fun SettleUpDialog(
    members: List<Member>,
    currentUserId: String,
    prefilledDebt: Debt? = null,
    contextName: String? = null,
    debts: List<Debt> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: suspend (Settlement) -> Result<Settlement>
) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val locale = Locale.getDefault()
    // Idempotency key: one per dialog opening, reused if the payment is retried.
    val settlementId = remember { newId() }
    val currencies = remember(prefilledDebt, debts) {
        (listOfNotNull(prefilledDebt?.amount?.currency) + debts.map { it.amount.currency })
            .distinct()
            .ifEmpty { listOf(Currencies.default) }
    }
    var currency by remember { mutableStateOf(currencies.first()) }
    var isSubmitting by remember { mutableStateOf(false) }

    // Initial payer selection based on prefilled debt or user debts
    val defaultFromId = remember(prefilledDebt, debts, currentUserId, members) {
        when {
            prefilledDebt != null -> prefilledDebt.fromMemberId
            debts.any { it.fromMemberId == currentUserId } -> currentUserId
            debts.any { it.toMemberId == currentUserId } -> debts.first { it.toMemberId == currentUserId }.fromMemberId
            members.any { it.id == currentUserId } -> currentUserId
            else -> members.firstOrNull()?.id ?: currentUserId
        }
    }

    var fromMemberId by remember { mutableStateOf(defaultFromId) }

    // Initial recipient selection
    val defaultToId = remember(prefilledDebt, debts, fromMemberId, members) {
        when {
            prefilledDebt != null -> prefilledDebt.toMemberId
            debts.any { it.fromMemberId == fromMemberId } -> debts.first { it.fromMemberId == fromMemberId }.toMemberId
            debts.any { it.toMemberId == fromMemberId } -> debts.first { it.toMemberId == fromMemberId }.fromMemberId
            else -> members.firstOrNull { it.id != fromMemberId }?.id ?: fromMemberId
        }
    }

    var toMemberId by remember { mutableStateOf(defaultToId) }

    var picking by remember { mutableStateOf<SettlePick?>(null) }

    // The outstanding debt between the selected payer and recipient; its groupId is where the payment is recorded.
    val debtBeingSettled = debtToSettle(debts, prefilledDebt, fromMemberId, toMemberId, currency)
    val currentDebt = debtBeingSettled?.amount ?: Money.zero(currency)

    // Amount text state
    var amountText by remember {
        mutableStateOf(
            when {
                prefilledDebt != null -> Formatters.plainAmount(prefilledDebt.amount, locale)
                currentDebt.isPositive -> Formatters.plainAmount(currentDebt, locale)
                else -> ""
            }
        )
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    val memberMap = remember(members) { members.associateBy { it.id } }
    val payerName = if (fromMemberId == currentUserId) "You" else memberMap[fromMemberId]?.name ?: "Payer"
    val recipientName = if (toMemberId == currentUserId) "You" else memberMap[toMemberId]?.name ?: "Recipient"

    // Parsed in the debt's currency; Money comparison guards against mixing currencies.
    val parsed = MoneyParser.parse(amountText, currency, locale)
    val entered = (parsed as? MoneyParseResult.Ok)?.money
    val remaining = entered?.let { currentDebt - it }

    AlertDialog(
        onDismissRequest = {
            if (!isSubmitting) onDismiss()
        },
        shape = RoundedCornerShape(20.dp),
        title = {
            Column {
                Text(
                    text = "Record a Payment (Settle Up)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (!contextName.isNullOrBlank()) {
                    Text(
                        text = "Context: $contextName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Payer and recipient: searchable pickers, since member lists can grow.
                val options = members.map { member ->
                    PickerOption(
                        id = member.id,
                        label = if (member.id == currentUserId) stringResource(R.string.name_you) else member.name,
                        supportingText = member.email,
                        badge = if (member.isGuest) stringResource(R.string.badge_guest) else null,
                    )
                }
                val optionLabel = { id: String -> options.firstOrNull { it.id == id }?.label ?: "" }
                Text(
                    text = "Payer (Who sent money?)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                PickerField(
                    value = optionLabel(fromMemberId),
                    actionDescription = stringResource(R.string.settle_select_payer),
                    onClick = { picking = SettlePick.PAYER },
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Recipient (Who received money?)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                PickerField(
                    value = optionLabel(toMemberId),
                    actionDescription = stringResource(R.string.settle_select_recipient),
                    onClick = { picking = SettlePick.RECIPIENT },
                )
                when (picking) {
                    null -> Unit
                    SettlePick.PAYER -> SearchablePickerDialog(
                        title = stringResource(R.string.settle_select_payer),
                        options = options,
                        selectedIds = setOf(fromMemberId),
                        multiSelect = false,
                        onDismiss = { picking = null },
                        onConfirm = { ids ->
                            val id = ids.first()
                            fromMemberId = id
                            if (toMemberId == id) toMemberId = members.firstOrNull { it.id != id }?.id ?: id
                            errorMessage = null
                            picking = null
                        },
                    )
                    SettlePick.RECIPIENT -> SearchablePickerDialog(
                        title = stringResource(R.string.settle_select_recipient),
                        options = options.filter { it.id != fromMemberId },
                        selectedIds = setOf(toMemberId),
                        multiSelect = false,
                        onDismiss = { picking = null },
                        onConfirm = { ids ->
                            toMemberId = ids.first()
                            errorMessage = null
                            picking = null
                        },
                    )
                }

                if (currencies.size > 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.currency_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currencies.forEach { option ->
                            FilterChip(
                                selected = currency == option,
                                onClick = {
                                    currency = option
                                    errorMessage = null
                                },
                                label = { Text(option.code) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Current Debt Info Card & Quick Fill
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Current Outstanding Debt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (currentDebt.isPositive) {
                                Text(
                                    text = "$payerName owes $recipientName ${Formatters.money(currentDebt)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = OwesOrange
                                )
                            } else {
                                Text(
                                    text = "No current debt between them",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (currentDebt.isPositive) {
                            OutlinedButton(
                                onClick = {
                                    amountText = Formatters.plainAmount(currentDebt, locale)
                                    errorMessage = null
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Full Amount", fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Amount Field
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settle_amount_label, currency.code)) },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Real-time Balance Preview & Overpayment Warning
                if (remaining != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                remaining.isZero -> OwedGreen.copy(alpha = 0.12f)
                                remaining.isNegative -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                                else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    remaining.isZero -> Icons.Default.Check
                                    remaining.isNegative -> Icons.Default.Warning
                                    else -> Icons.Default.Info
                                },
                                contentDescription = null,
                                tint = when {
                                    remaining.isZero -> OwedGreen
                                    remaining.isNegative -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    remaining.isZero -> "Exact settlement: balance will be settled up (${Formatters.money(remaining)})"
                                    remaining.isPositive -> "Remaining: $payerName will still owe ${Formatters.money(remaining)}"
                                    else -> stringResource(R.string.settle_overpayment, Formatters.money(-remaining))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    remaining.isZero -> OwedGreen
                                    remaining.isNegative -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }

                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(10.dp))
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
                enabled = !isSubmitting,
                shape = RoundedCornerShape(10.dp),
                onClick = {
                    if (fromMemberId == toMemberId) {
                        errorMessage = "Payer and recipient cannot be the same person"
                        return@Button
                    }
                    val amount = when (parsed) {
                        is MoneyParseResult.Ok -> parsed.money
                        is MoneyParseResult.Invalid -> {
                            errorMessage = resources.getString(parsed.reason.messageRes())
                            return@Button
                        }
                    }
                    // Overpayment is blocked (docs/PLAN.md §1): a payment can't exceed the outstanding debt.
                    if (amount > currentDebt) {
                        errorMessage = resources.getString(R.string.settle_error_overpayment, Formatters.money(currentDebt))
                        return@Button
                    }
                    scope.launch {
                        isSubmitting = true
                        val result = onConfirm(
                            Settlement(id = settlementId, groupId = debtBeingSettled?.groupId, fromMemberId = fromMemberId, toMemberId = toMemberId, amount = amount)
                        )
                        isSubmitting = false
                        if (result.isSuccess) {
                            onDismiss()
                        } else {
                            errorMessage = result.exceptionOrNull()?.localizedMessage ?: "Failed to process settlement"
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
                    Text("Recording...")
                } else {
                    Text("Confirm Payment")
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

private enum class SettlePick { PAYER, RECIPIENT }

/**
 * The debt a payment from [fromId] to [toId] in [currency] settles: the one the dialog was opened
 * from when it matches, else the first match. Null when they don't owe each other anything.
 */
internal fun debtToSettle(debts: List<Debt>, prefilled: Debt?, fromId: String, toId: String, currency: CurrencyCode): Debt? {
    fun Debt.matches() = fromMemberId == fromId && toMemberId == toId && amount.currency == currency
    return prefilled?.takeIf { it.matches() } ?: debts.firstOrNull { it.matches() }
}
