package com.example.splitwise.ui.components

import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.currency_select
import com.example.splitwise.resources.money_error_ambiguous
import com.example.splitwise.resources.money_error_empty
import com.example.splitwise.resources.money_error_not_a_number
import com.example.splitwise.resources.money_error_not_positive
import com.example.splitwise.resources.money_error_too_large
import com.example.splitwise.resources.money_error_too_many_decimals
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.domain.money.CurrencyCode
import com.example.splitwise.domain.money.MoneyParseResult

/** Field error for an amount [com.example.splitwise.domain.money.MoneyParser] rejected. */
fun MoneyParseResult.Invalid.Reason.messageRes(): StringResource = when (this) {
    MoneyParseResult.Invalid.Reason.EMPTY -> Res.string.money_error_empty
    MoneyParseResult.Invalid.Reason.NOT_A_NUMBER -> Res.string.money_error_not_a_number
    MoneyParseResult.Invalid.Reason.TOO_MANY_DECIMALS -> Res.string.money_error_too_many_decimals
    MoneyParseResult.Invalid.Reason.NOT_POSITIVE -> Res.string.money_error_not_positive
    MoneyParseResult.Invalid.Reason.TOO_LARGE -> Res.string.money_error_too_large
    MoneyParseResult.Invalid.Reason.AMBIGUOUS_SEPARATOR -> Res.string.money_error_ambiguous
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
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = selected.code, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Icon(Icons.Default.ArrowDropDown, contentDescription = stringResource(Res.string.currency_select))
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
