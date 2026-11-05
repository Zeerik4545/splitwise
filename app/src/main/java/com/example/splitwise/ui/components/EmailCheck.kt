package com.example.splitwise.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.email_check_disposable
import com.example.splitwise.resources.email_check_no_domain
import com.example.splitwise.resources.email_check_no_mail
import com.example.splitwise.resources.email_check_test
import com.example.splitwise.resources.email_check_typo
import com.example.splitwise.resources.email_check_use
import com.example.splitwise.data.email.MailDomainChecker
import com.example.splitwise.data.email.MailDomainStatus
import com.example.splitwise.data.isPlausibleEmail
import com.example.splitwise.data.model.Invitation
import com.example.splitwise.domain.email.EmailIssue
import com.example.splitwise.domain.email.checkEmail
import kotlinx.coroutines.delay

/**
 * Warning for the address being typed: the offline checks at once, then (after a 600 ms pause) a DNS
 * lookup of the domain for well-formed addresses the offline checks passed. Null while it looks fine.
 */
@Composable
fun rememberEmailIssue(email: String): EmailIssue? {
    val clean = Invitation.normalize(email)
    val offline = remember(clean) { if (isPlausibleEmail(clean)) checkEmail(clean) else null }
    var online by remember(clean) { mutableStateOf<EmailIssue?>(null) }
    LaunchedEffect(clean) {
        if (offline != null || !isPlausibleEmail(clean)) return@LaunchedEffect
        delay(600)
        online = when (MailDomainChecker.check(clean.substringAfterLast('@'))) {
            MailDomainStatus.NO_DOMAIN -> EmailIssue.NoDomain
            MailDomainStatus.NO_MAIL -> EmailIssue.NoMailServer
            else -> null
        }
    }
    return offline ?: online
}

@Composable
fun emailIssueText(issue: EmailIssue): String = when (issue) {
    is EmailIssue.Typo -> stringResource(Res.string.email_check_typo, issue.suggestion)
    EmailIssue.TestAddress -> stringResource(Res.string.email_check_test)
    EmailIssue.Disposable -> stringResource(Res.string.email_check_disposable)
    EmailIssue.NoDomain -> stringResource(Res.string.email_check_no_domain)
    EmailIssue.NoMailServer -> stringResource(Res.string.email_check_no_mail)
}

/**
 * Polite warning line under an email field; not red, because it never blocks (red is the field's error).
 * For a typo it offers the fix, which [onUseSuggestion] puts in the field.
 */
@Composable
fun EmailWarning(issue: EmailIssue?, onUseSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    if (issue == null) return
    Column(modifier) {
        // Inset like the field's supporting text.
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(
                text = emailIssueText(issue),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (issue is EmailIssue.Typo) {
            // Secondary (cobalt) keeps the label at 4.5:1 on dialog surfaces, where primary orange falls short.
            TextButton(
                onClick = { onUseSuggestion(issue.suggestion) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.padding(start = 4.dp), // + 12dp content padding: the label lines up with the icon
            ) { Text(stringResource(Res.string.email_check_use, issue.suggestion)) }
        }
    }
}
