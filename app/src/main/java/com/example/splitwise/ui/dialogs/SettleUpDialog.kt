package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.splitwise.domain.financial.CurrencyUtils
import com.example.splitwise.theme.OwedGreen
import com.example.splitwise.theme.OwesOrange
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Context-Safe Settlement Dialog (UX-05, MF-14).
 * Scopes payer and recipient strictly to active group/friend context.
 * Displays current debt, supports 1-tap exact full debt settlement,
 * provides real-time remaining balance preview, and detects overpayment.
 */
@Composable
fun SettleUpDialog(
    members: List<Member>,
    currentUserId: String,
    prefilledDebt: Debt? = null,
    contextName: String? = null,
    debts: List<Debt> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: suspend (fromMemberId: String, toMemberId: String, amount: Double) -> Result<Settlement>
) {
    val scope = rememberCoroutineScope()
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

    // Find the outstanding debt between the selected payer and recipient
    val currentDebt = remember(fromMemberId, toMemberId, debts) {
        debts.find { it.fromMemberId == fromMemberId && it.toMemberId == toMemberId }?.amount ?: 0.0
    }

    // Amount text state
    var amountText by remember {
        mutableStateOf(
            if (prefilledDebt != null) {
                String.format(Locale.US, "%.2f", prefilledDebt.amount)
            } else if (currentDebt > 0.0) {
                String.format(Locale.US, "%.2f", currentDebt)
            } else ""
        )
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    val memberMap = remember(members) { members.associateBy { it.id } }
    val payerName = if (fromMemberId == currentUserId) "You" else memberMap[fromMemberId]?.name ?: "Payer"
    val recipientName = if (toMemberId == currentUserId) "You" else memberMap[toMemberId]?.name ?: "Recipient"

    // Parse input amount in cents
    val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
    val enteredCents = CurrencyUtils.toCents(enteredAmount)
    val currentDebtCents = CurrencyUtils.toCents(currentDebt)
    val remainingCents = currentDebtCents - enteredCents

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
                // Payer selection
                Text(
                    text = "Payer (Who sent money?)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    members.forEach { member ->
                        val label = if (member.id == currentUserId) "You" else member.name
                        FilterChip(
                            selected = fromMemberId == member.id,
                            onClick = {
                                fromMemberId = member.id
                                if (toMemberId == member.id) {
                                    toMemberId = members.firstOrNull { it.id != member.id }?.id ?: member.id
                                }
                                errorMessage = null
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Recipient selection
                Text(
                    text = "Recipient (Who received money?)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    members.filter { it.id != fromMemberId }.forEach { member ->
                        val label = if (member.id == currentUserId) "You" else member.name
                        FilterChip(
                            selected = toMemberId == member.id,
                            onClick = {
                                toMemberId = member.id
                                errorMessage = null
                            },
                            label = { Text(label) }
                        )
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
                            if (currentDebt > 0.0) {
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

                        if (currentDebt > 0.0) {
                            OutlinedButton(
                                onClick = {
                                    amountText = String.format(Locale.US, "%.2f", currentDebt)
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
                    label = { Text("Payment Amount ($)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // Real-time Balance Preview & Overpayment Warning
                if (enteredAmount > 0.0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = when {
                                remainingCents == 0L -> OwedGreen.copy(alpha = 0.12f)
                                remainingCents < 0L -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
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
                                    remainingCents == 0L -> Icons.Default.Check
                                    remainingCents < 0L -> Icons.Default.Warning
                                    else -> Icons.Default.Info
                                },
                                contentDescription = null,
                                tint = when {
                                    remainingCents == 0L -> OwedGreen
                                    remainingCents < 0L -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    remainingCents == 0L -> "Exact settlement: balance will be settled up (${Formatters.moneyCents(0)})"
                                    remainingCents > 0L -> "Remaining: $payerName will still owe ${Formatters.moneyCents(remainingCents)}"
                                    else -> "Overpayment: exceeds debt by ${Formatters.moneyCents(-remainingCents)}. $recipientName will now owe $payerName!"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = when {
                                    remainingCents == 0L -> OwedGreen
                                    remainingCents < 0L -> MaterialTheme.colorScheme.error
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
                    val amount = amountText.toDoubleOrNull()
                    if (fromMemberId == toMemberId) {
                        errorMessage = "Payer and recipient cannot be the same person"
                        return@Button
                    }
                    if (amount == null || amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
                        errorMessage = "Please enter a valid positive payment amount"
                        return@Button
                    }
                    scope.launch {
                        isSubmitting = true
                        val result = onConfirm(fromMemberId, toMemberId, amount)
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
