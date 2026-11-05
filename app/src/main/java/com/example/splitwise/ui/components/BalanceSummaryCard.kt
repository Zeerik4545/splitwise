package com.example.splitwise.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.balance_card_title
import com.example.splitwise.resources.balance_metric_owe
import com.example.splitwise.resources.balance_metric_owed
import com.example.splitwise.resources.balance_settled_up
import com.example.splitwise.resources.balance_you_are_owed
import com.example.splitwise.resources.balance_you_owe
import com.example.splitwise.resources.m8_waiting_to_sync
import com.example.splitwise.resources.mg_route_now
import com.example.splitwise.domain.ledger.RouteStop
import com.example.splitwise.domain.money.Money
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.InkSoft
import com.example.splitwise.theme.OwedGreenOnDark
import com.example.splitwise.theme.OwesOrangeOnDark
import com.example.splitwise.theme.TabularFigures
import com.example.splitwise.theme.smallCurrency
import com.example.splitwise.ui.CurrencySummary
import com.example.splitwise.ui.format.Formatters
import com.example.splitwise.ui.sync.LocalPendingIds

private val PanelText = Color.White
private val PanelMuted = Color(0xFFA9B4C0) // 8.8:1 on Ink

/**
 * The user's balance in one currency as an ink signage panel; Overview shows one per currency (never a
 * converted total). [stops] is the route that led here, drawn as a line strip: filled station = confirmed,
 * ring = still waiting to sync. [lineColor] is the leading group's line. [emptyRouteNote] stands in for the
 * strip when there are no stops yet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BalanceSummaryCard(
    summary: CurrencySummary,
    modifier: Modifier = Modifier,
    stops: List<RouteStop> = emptyList(),
    stopLabel: @Composable (RouteStop) -> String = { it.title.orEmpty() },
    lineColor: Color = MaterialTheme.colorScheme.primary,
    emptyRouteNote: String? = null,
) {
    val net = summary.net
    // Dark theme: lift the panel off the near-ink ground.
    val panel = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) InkSoft else Ink
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(panel, MaterialTheme.shapes.large)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(
            text = stringResource(Res.string.balance_card_title, net.currency.code),
            style = MaterialTheme.typography.labelLarge,
            color = PanelMuted,
        )
        Spacer(Modifier.height(4.dp))
        FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = smallCurrency(signed(net)),
                // Ltr: a leading +/- would otherwise land after the number in RTL layouts.
                style = MaterialTheme.typography.displaySmall.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
                color = PanelText,
            )
            Text(
                text = stringResource(
                    when {
                        net.isPositive -> Res.string.balance_you_are_owed
                        net.isNegative -> Res.string.balance_you_owe
                        else -> Res.string.balance_settled_up
                    }
                ),
                style = MaterialTheme.typography.titleSmall,
                color = PanelMuted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (stops.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            RouteStrip(stops, stopLabel, lineColor, panel)
        } else if (emptyRouteNote != null) {
            Spacer(Modifier.height(12.dp))
            Text(emptyRouteNote, style = MaterialTheme.typography.bodyMedium, color = PanelMuted)
        }

        Spacer(Modifier.height(16.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = if (LocalDensity.current.fontScale >= 1.5f) 1 else 2, // large font: stack, so amounts don't wrap
        ) {
            BalanceMetric(stringResource(Res.string.balance_metric_owed), summary.youAreOwed, OwedGreenOnDark)
            BalanceMetric(stringResource(Res.string.balance_metric_owe), summary.youOwe, OwesOrangeOnDark)
        }
    }
}

/**
 * The latest stops of one line as a metro strip ending at a "Your balance now" terminus. Shows as many stops as
 * fit the panel at the current font size (never scrolls, never truncates a label; labels wrap at spaces).
 */
@Composable
private fun RouteStrip(stops: List<RouteStop>, stopLabel: @Composable (RouteStop) -> String, lineColor: Color, panel: Color) {
    val pending = LocalPendingIds.current
    val waiting = stringResource(Res.string.m8_waiting_to_sync)
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / (88.dp * scale)).toInt().coerceIn(2, 4) // stops + terminus
        val shown = stops.takeLast(columns - 1)
        Row(Modifier.fillMaxWidth()) {
            shown.forEach { stop ->
                val isPending = stop.id in pending
                Station(
                    label = stopLabel(stop),
                    value = if (isPending) waiting else signed(stop.delta),
                    lineColor = lineColor, panel = panel, hollow = isPending, terminus = false,
                    modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { if (isPending) stateDescription = waiting },
                )
            }
            Station(
                label = stringResource(Res.string.mg_route_now), value = null,
                lineColor = lineColor, panel = panel, hollow = false, terminus = true,
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
            )
        }
    }
}

/** One station: dot on the track (ring = pending), the track running on to the next station, label and value below. */
@Composable
private fun Station(
    label: String, value: String?, lineColor: Color, panel: Color, hollow: Boolean, terminus: Boolean, modifier: Modifier,
) {
    Column(
        modifier = modifier
            .drawBehind {
                val y = 8.dp.toPx()
                val r = (if (terminus) 8.dp else 7.dp).toPx()
                val rtl = layoutDirection == LayoutDirection.Rtl
                fun x(v: Float) = if (rtl) size.width - v else v
                if (!terminus) drawLine(lineColor, Offset(x(r), y), Offset(x(size.width + 1f), y), strokeWidth = 4.dp.toPx())
                when {
                    terminus -> drawCircle(lineColor, radius = r, center = Offset(x(r), y))
                    hollow -> {
                        drawCircle(panel, radius = r - 1.dp.toPx(), center = Offset(x(r), y))
                        drawCircle(lineColor, radius = r - 1.5.dp.toPx(), center = Offset(x(r), y), style = Stroke(3.dp.toPx()))
                    }
                    else -> {
                        drawCircle(PanelText, radius = r, center = Offset(x(r), y))
                        drawCircle(lineColor, radius = r - 1.5.dp.toPx(), center = Offset(x(r), y), style = Stroke(3.dp.toPx()))
                    }
                }
            }
            .padding(top = 24.dp, end = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PanelMuted)
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
                color = PanelText,
            )
        }
    }
}

@Composable
private fun BalanceMetric(label: String, amount: Money, amountColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(8.dp).background(amountColor, MaterialTheme.shapes.extraSmall))
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = PanelMuted)
            Text(
                text = Formatters.money(amount),
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontFeatureSettings = TabularFigures),
                color = amountColor,
            )
        }
    }
}

private fun signed(money: Money) = if (money.isPositive) "+" + Formatters.money(money) else Formatters.money(money)
