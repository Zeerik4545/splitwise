package com.example.splitwise.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.Dp
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.example.splitwise.AccountAppearance
import com.example.splitwise.AccountCurrency
import com.example.splitwise.AccountPrivacy
import com.example.splitwise.AccountProfile
import com.example.splitwise.AccountSecurity
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.account_sign_out
import com.example.splitwise.resources.acct_notifications_off
import com.example.splitwise.resources.acct_notifications_on
import com.example.splitwise.resources.acct_row_appearance
import com.example.splitwise.resources.acct_row_currency
import com.example.splitwise.resources.acct_row_notifications
import com.example.splitwise.resources.acct_row_privacy
import com.example.splitwise.resources.acct_row_profile
import com.example.splitwise.resources.acct_row_security
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.ui.platform.LocalPlatformActions
import com.example.splitwise.ui.components.AvatarBadge

/** Account hub (M9): who you are, then one row per settings screen, then sign out. */
@Composable
fun AccountScreen(
    member: Member,
    onSignOut: () -> Unit,
    onOpen: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    topPadding: Dp = 0.dp,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = topPadding, bottom = LocalBottomGlassPadding.current)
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

        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            HubRow(Icons.Outlined.Person, Res.string.acct_row_profile, null) { onOpen(AccountProfile) }
            HubRow(Icons.Outlined.Payments, Res.string.acct_row_currency, member.preferredCurrency.code) { onOpen(AccountCurrency) }
            HubRow(Icons.Outlined.Palette, Res.string.acct_row_appearance, null) { onOpen(AccountAppearance) }
            NotificationsRow()
            HubRow(Icons.Outlined.Lock, Res.string.acct_row_security, null) { onOpen(AccountSecurity) }
            HubRow(Icons.Outlined.PrivacyTip, Res.string.acct_row_privacy, null, divider = false) { onOpen(AccountPrivacy) }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(Res.string.account_sign_out))
        }
    }
}

/** On or off as the system has it (re-read on return from its settings, where each kind is switched). */
@Composable
private fun NotificationsRow() {
    val actions = LocalPlatformActions.current
    // Android answers at once, so the first frame already has it; iOS a moment later.
    var on by remember { mutableStateOf(false).apply { actions.notificationsEnabled { value = it } } }
    LifecycleResumeEffect(Unit) {
        actions.notificationsEnabled { on = it }
        onPauseOrDispose {}
    }
    val state = stringResource(if (on) Res.string.acct_notifications_on else Res.string.acct_notifications_off)
    HubRow(Icons.Outlined.Notifications, Res.string.acct_row_notifications, state) { actions.openNotificationSettings() }
}

@Composable
private fun HubRow(icon: ImageVector, label: StringResource, value: String?, divider: Boolean = true, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(label)) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value != null) Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.heightIn(min = 56.dp).clickable(onClick = onClick),
    )
    if (divider) HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
