package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.splitwise.theme.AzureBright
import com.example.splitwise.theme.AzureDeep
import com.example.splitwise.theme.InkNavy
import com.example.splitwise.theme.OwedGreenOnDark
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.ui.UserSummary
import java.util.Locale

@Composable
fun BalanceSummaryCard(
    summary: UserSummary,
    modifier: Modifier = Modifier,
) {
    val heroShape = RoundedCornerShape(28.dp)

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = heroShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(InkNavy, AzureDeep, AzureBright),
                    ),
                )
                .fillMaxWidth()
                .padding(22.dp),
        ) {
            Text(
                text = "TOTAL BALANCE",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.74f),
                letterSpacing = 1.2.sp,
            )

            Spacer(modifier = Modifier.height(6.dp))

            val net = summary.netBalance
            val netFormatted = String.format(Locale.US, "%.2f", kotlin.math.abs(net))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = when {
                        net > 0.01 -> "+$$netFormatted"
                        net < -0.01 -> "-$$netFormatted"
                        else -> "$0.00"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = when {
                        net > 0.01 -> "  you are owed"
                        net < -0.01 -> "  you owe"
                        else -> "  settled up"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BalanceMetric(
                    label = "You are owed",
                    amount = summary.totalYouAreOwed,
                    amountColor = OwedGreenOnDark,
                    modifier = Modifier.weight(1f),
                )
                BalanceMetric(
                    label = "You owe",
                    amount = summary.totalYouOwe,
                    amountColor = OwesOrangeOnDark,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BalanceMetric(
    label: String,
    amount: Double,
    amountColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "$" + String.format(Locale.US, "%.2f", amount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = amountColor,
            )
        }
    }
}
