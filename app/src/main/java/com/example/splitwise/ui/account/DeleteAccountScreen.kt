package com.example.splitwise.ui.account

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.R
import com.example.splitwise.data.AccountDeletionResult
import com.example.splitwise.data.Reauthentication
import com.example.splitwise.data.auth.CredentialManagerGoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/** Google re-authentication before deleting an account; UI tests provide a fake. Sign in with Apple joins it on iOS. */
val LocalGoogleIdTokenProvider = staticCompositionLocalOf<GoogleIdTokenProvider> { CredentialManagerGoogleIdTokenProvider() }

/**
 * Account deletion (docs/PLAN.md M9): what goes and what stays; the open balances, if any, and nothing else; otherwise
 * re-authenticate (password, or Google) and confirm in a dialog. On success the session ends and the app shows sign-in.
 */
@Composable
fun DeleteAccountScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val usesPassword = remember { viewModel.securityInfo().usesPassword }
    // Plain remember, not rememberSaveable: the password must not land in saved instance state.
    var password by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var blocked by remember { mutableStateOf<List<Debt>?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val google = LocalGoogleIdTokenProvider.current
    val openBalances = blocked ?: uiState.overallDebts
    val back = { if (!busy) onBack() }
    BackHandler(onBack = back)

    fun delete() = scope.launch {
        busy = true
        error = null
        val proof = if (usesPassword) Reauthentication.Password(password) else when (val token = google.getIdToken(context)) {
            is GoogleTokenResult.Success -> Reauthentication.Google(token.idToken)
            GoogleTokenResult.Cancelled -> null
            GoogleTokenResult.NotConfigured -> null.also { error = context.getString(R.string.auth_google_not_configured) }
            is GoogleTokenResult.Error -> null.also { error = token.message }
        }
        when (val result = proof?.let { viewModel.deleteAccount(it) }) {
            null -> Unit
            // The session has already ended, so this screen is about to go: the message outlives it.
            AccountDeletionResult.Done -> Toast.makeText(context.applicationContext, R.string.delete_account_done, Toast.LENGTH_LONG).show()
            is AccountDeletionResult.Blocked -> blocked = result.openBalances
            AccountDeletionResult.NeedsReauth ->
                error = context.getString(if (usesPassword) R.string.delete_account_err_password else R.string.delete_account_err_google)
            is AccountDeletionResult.Failed -> error = context.getString(
                when {
                    result.dataRemoved -> R.string.delete_account_err_partial
                    result.error == PasswordChangeError.OFFLINE -> R.string.delete_account_err_offline
                    result.error == PasswordChangeError.TOO_MANY_REQUESTS -> R.string.delete_account_err_too_many
                    else -> R.string.delete_account_err_other
                },
            )
        }
        busy = false
    }

    SubScreen(R.string.delete_account_title, back) {
        Block {
            Text(stringResource(R.string.delete_account_removed_heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Body(stringResource(R.string.delete_account_removed_body), Modifier.padding(top = 4.dp))
        }
        Block {
            Text(stringResource(R.string.delete_account_kept_heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Body(stringResource(R.string.delete_account_kept_body), Modifier.padding(top = 4.dp))
        }

        if (openBalances.isNotEmpty()) {
            Heading(R.string.delete_account_blocked_heading)
            Body(stringResource(R.string.delete_account_blocked_body))
            Block {
                openBalances.forEach { debt -> OpenBalance(debt, uiState) }
            }
            return@SubScreen
        }

        Heading(R.string.delete_account_confirm_heading)
        if (usesPassword) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                label = { Text(stringResource(R.string.delete_account_password_label)) },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Body(stringResource(R.string.delete_account_google_body))
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (busy) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            ) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.delete_account_progress), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = { confirming = true },
            enabled = !busy && (!usesPassword || password.isNotEmpty()),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.delete_account_button)) }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.delete_account_dialog_title)) },
            text = { Text(stringResource(R.string.delete_account_dialog_body)) },
            confirmButton = {
                // Standard Material dialog actions: text buttons, the destructive one in the error colour.
                TextButton(
                    onClick = { confirming = false; delete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.delete_account_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.delete_account_dialog_cancel)) }
            },
        )
    }
}

/** "You owe Sarah Chen $12.00" over "In Trip to Tokyo" (or "Outside groups"), read as one. */
@Composable
private fun OpenBalance(debt: Debt, uiState: SplitwiseUiState) {
    val someone = stringResource(R.string.delete_account_someone)
    fun name(id: String) = uiState.displayMembers.find { it.id == id }?.name ?: someone
    val amount = Formatters.money(debt.amount)
    val line = if (debt.fromMemberId == uiState.currentUser?.id) {
        stringResource(R.string.delete_account_you_owe, name(debt.toMemberId), amount)
    } else {
        stringResource(R.string.delete_account_owes_you, name(debt.fromMemberId), amount)
    }
    val group = debt.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(line, style = MaterialTheme.typography.bodyLarge)
        Body(group?.let { stringResource(R.string.delete_account_in_group, it) } ?: stringResource(R.string.delete_account_direct))
    }
}
