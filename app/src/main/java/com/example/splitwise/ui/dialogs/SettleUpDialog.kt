package com.example.splitwise.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.model.Member
import java.util.Locale

@Composable
fun SettleUpDialog(
    members: List<Member>,
    currentUserId: String,
    prefilledDebt: Debt? = null,
    onDismiss: () -> Unit,
    onConfirm: (fromMemberId: String, toMemberId: String, amount: Double) -> Unit
) {
    var fromMemberId by remember {
        mutableStateOf(prefilledDebt?.fromMemberId ?: currentUserId)
    }

    val defaultToId = prefilledDebt?.toMemberId
        ?: members.firstOrNull { it.id != fromMemberId }?.id
        ?: currentUserId

    var toMemberId by remember {
        mutableStateOf(defaultToId)
    }

    var amountText by remember {
        mutableStateOf(
            if (prefilledDebt != null) {
                String.format(Locale.US, "%.2f", prefilledDebt.amount)
            } else ""
        )
    }

    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Record a Payment (Settle Up)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Payer
                Text(
                    text = "Payer (Who sent money?)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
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
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Recipient
                Text(
                    text = "Recipient (Who received money?)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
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
                            onClick = { toMemberId = member.id },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Amount
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMessage = null },
                    label = { Text("Amount ($)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                errorMessage?.let { error ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    if (fromMemberId == toMemberId) {
                        errorMessage = "Payer and recipient cannot be the same person"
                        return@Button
                    }
                    if (amount == null || amount <= 0.0) {
                        errorMessage = "Please enter a valid positive amount"
                        return@Button
                    }
                    onConfirm(fromMemberId, toMemberId, amount)
                }
            ) {
                Text("Confirm Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
