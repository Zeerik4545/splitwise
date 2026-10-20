package com.example.splitwise.ui.account

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.AccountAppearance
import com.example.splitwise.AccountCurrency
import com.example.splitwise.AccountPrivacy
import com.example.splitwise.AccountProfile
import com.example.splitwise.AccountSecurity
import com.example.splitwise.R
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.ui.components.AvatarBadge

/** Account hub (M9): who you are, then one row per settings screen, then sign out. */
@Composable
fun AccountScreen(
    member: Member,
    onSignOut: () -> Unit,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarBadge(initials = member.initials, colorHex = member.avatarColorHex, size = 56.dp)
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(member.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    member.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column {
            HubRow(R.string.acct_row_profile, null) { onOpen(AccountProfile) }
            HubRow(R.string.acct_row_currency, member.preferredCurrency.code) { onOpen(AccountCurrency) }
            HubRow(R.string.acct_row_appearance, null) { onOpen(AccountAppearance) }
            HubRow(R.string.acct_row_security, null) { onOpen(AccountSecurity) }
            HubRow(R.string.acct_row_privacy, null) { onOpen(AccountPrivacy) }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(R.string.account_sign_out))
        }
    }
}

@Composable
private fun HubRow(label: Int, value: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        trailingContent = value?.let { { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        modifier = Modifier.clickable(onClick = onClick),
    )
    HorizontalDivider()
}
