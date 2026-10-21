package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.res.stringResource
import com.example.splitwise.R
import com.example.splitwise.domain.money.Money
import com.example.splitwise.ui.CurrencySummary
import com.example.splitwise.ui.format.Formatters

/** The user's balance in one currency; Overview shows one card per currency (never a converted total). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BalanceSummaryCard(
    summary: CurrencySummary,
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
                text = stringResource(R.string.balance_card_title, summary.net.currency.code),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.74f),
                letterSpacing = 1.2.sp,
            )

            Spacer(modifier = Modifier.height(6.dp))

            val net = summary.net

            // FlowRow: at large font sizes the label moves under the amount instead of squeezing it.
            FlowRow(itemVerticalAlignment = Alignment.Bottom) {
                Text(
                    text = if (net.isPositive) "+" + Formatters.money(net) else Formatters.money(net),
                    // Ltr: a leading +/- would otherwise land after the number in RTL layouts.
                    style = MaterialTheme.typography.headlineLarge.copy(textDirection = TextDirection.Ltr),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "  " + stringResource(
                        when {
                            net.isPositive -> R.string.balance_you_are_owed
                            net.isNegative -> R.string.balance_you_owe
                            else -> R.string.balance_settled_up
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2, // large font: stack, so amounts don't wrap
            ) {
                BalanceMetric(
                    label = stringResource(R.string.balance_metric_owed),
                    amount = summary.youAreOwed,
                    amountColor = OwedGreenOnDark,
                    modifier = Modifier.weight(1f),
                )
                BalanceMetric(
                    label = stringResource(R.string.balance_metric_owe),
                    amount = summary.youOwe,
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
    amount: Money,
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
                text = Formatters.money(amount),
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                fontWeight = FontWeight.Bold,
                color = amountColor,
            )
        }
    }
}
