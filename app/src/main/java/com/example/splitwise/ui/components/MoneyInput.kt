package com.example.splitwise.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.MoneyParseResult

/** Field error for an amount [com.example.splitwise.domain.money.MoneyParser] rejected. */
@StringRes
fun MoneyParseResult.Invalid.Reason.messageRes(): Int = when (this) {
    MoneyParseResult.Invalid.Reason.EMPTY -> R.string.money_error_empty
    MoneyParseResult.Invalid.Reason.NOT_A_NUMBER -> R.string.money_error_not_a_number
    MoneyParseResult.Invalid.Reason.TOO_MANY_DECIMALS -> R.string.money_error_too_many_decimals
    MoneyParseResult.Invalid.Reason.NOT_POSITIVE -> R.string.money_error_not_positive
    MoneyParseResult.Invalid.Reason.TOO_LARGE -> R.string.money_error_too_large
    MoneyParseResult.Invalid.Reason.AMBIGUOUS_SEPARATOR -> R.string.money_error_ambiguous
}

/** Dropdown over [options] (the supported currencies by default). */
@Composable
fun CurrencyPicker(
    selected: CurrencyCode,
    onSelect: (CurrencyCode) -> Unit,
    modifier: Modifier = Modifier,
    options: List<CurrencyCode> = Currencies.supported,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = selected.code, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Icon(Icons.Default.ArrowDropDown, contentDescription = stringResource(R.string.currency_select))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { currency ->
                DropdownMenuItem(
                    text = { Text(currency.code) },
                    onClick = {
                        onSelect(currency)
                        expanded = false
                    },
                )
            }
        }
    }
}
