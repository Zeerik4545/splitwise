package com.example.splitwise.ui.account

import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.autofill.ContentType
import com.example.splitwise.ui.platform.BackHandler
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.splitwise.ui.platform.LocalPlatformActions
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_google_not_configured
import com.example.splitwise.resources.delete_account_blocked_body
import com.example.splitwise.resources.delete_account_blocked_heading
import com.example.splitwise.resources.delete_account_button
import com.example.splitwise.resources.delete_account_confirm_heading
import com.example.splitwise.resources.delete_account_dialog_body
import com.example.splitwise.resources.delete_account_dialog_cancel
import com.example.splitwise.resources.delete_account_dialog_confirm
import com.example.splitwise.resources.delete_account_dialog_title
import com.example.splitwise.resources.delete_account_direct
import com.example.splitwise.resources.delete_account_done
import com.example.splitwise.resources.delete_account_err_apple
import com.example.splitwise.resources.delete_account_err_google
import com.example.splitwise.resources.delete_account_err_not_synced
import com.example.splitwise.resources.delete_account_err_offline
import com.example.splitwise.resources.delete_account_err_other
import com.example.splitwise.resources.delete_account_err_partial
import com.example.splitwise.resources.delete_account_err_password
import com.example.splitwise.resources.delete_account_err_too_many
import com.example.splitwise.resources.delete_account_apple_body
import com.example.splitwise.resources.delete_account_google_body
import com.example.splitwise.resources.delete_account_in_group
import com.example.splitwise.resources.delete_account_kept_body
import com.example.splitwise.resources.delete_account_kept_heading
import com.example.splitwise.resources.delete_account_owes_you
import com.example.splitwise.resources.delete_account_password_label
import com.example.splitwise.resources.delete_account_progress
import com.example.splitwise.resources.delete_account_removed_body
import com.example.splitwise.resources.delete_account_removed_heading
import com.example.splitwise.resources.delete_account_someone
import com.example.splitwise.resources.delete_account_title
import com.example.splitwise.resources.delete_account_you_owe
import com.example.splitwise.data.AccountDeletionResult
import com.example.splitwise.data.Reauthentication
import com.example.splitwise.data.auth.AppleSignInProvider
import com.example.splitwise.data.auth.GoogleIdTokenProvider
import com.example.splitwise.data.auth.NotConfiguredAppleSignIn
import com.example.splitwise.data.auth.GoogleTokenResult
import com.example.splitwise.data.model.Debt
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.ui.SplitwiseUiState
import com.example.splitwise.ui.SplitwiseViewModel
import com.example.splitwise.ui.format.Formatters
import kotlinx.coroutines.launch

/**
 * Google re-authentication before deleting an account: MainActivity provides the Activity's, UI tests a fake; without
 * one, Google says it isn't set up.
 */
val LocalGoogleIdTokenProvider = staticCompositionLocalOf { GoogleIdTokenProvider { GoogleTokenResult.NotConfigured } }

/** Apple re-authentication before deleting an Apple account (SplitwiseRoot provides the platform's). */
val LocalAppleSignInProvider = staticCompositionLocalOf<AppleSignInProvider> { NotConfiguredAppleSignIn }

/**
 * Account deletion (docs/PLAN.md M9): what goes and what stays; the open balances, if any, and nothing else; otherwise
 * re-authenticate (password, or Google) and confirm in a dialog. On success the session ends and the app shows sign-in.
 */
@Composable
fun DeleteAccountScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val usesPassword = remember { viewModel.securityInfo().usesPassword }
    val usesApple = remember { !usesPassword && viewModel.securityInfo().usesApple }
    // Plain remember, not rememberSaveable: the password must not land in saved instance state.
    var password by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var fetchingToken by remember { mutableStateOf(false) }
    var tokenError by remember { mutableStateOf<String?>(null) }
    // The deletion itself and its outcome live in the ViewModel, so they survive a rotation mid-way.
    val deleting by viewModel.deleting.collectAsStateWithLifecycle()
    val result by viewModel.deletion.collectAsStateWithLifecycle()
    // A new visit (not a rotation: rememberSaveable) starts without the last visit's outcome.
    var visited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!visited) { visited = true; viewModel.clearDeletionResult() } }
    val busy = fetchingToken || deleting
    val error = tokenError ?: result?.let { errorText(it, usesPassword, usesApple) }?.let { stringResource(it) }
    val scope = rememberCoroutineScope()
    val actions = LocalPlatformActions.current
    val google = LocalGoogleIdTokenProvider.current
    val apple = LocalAppleSignInProvider.current
    val openBalances = (result as? AccountDeletionResult.Blocked)?.openBalances ?: uiState.overallDebts
    val back = { if (!busy) onBack() }
    BackHandler(onBack = back)

    fun delete() = scope.launch {
        tokenError = null
        // Apple's sheet or web flow and Google's picker run in this scope, which ends with the screen: on Android they
        // hold the Activity. Only the proof goes on to the ViewModel.
        val proof = if (usesPassword) Reauthentication.Password(password) else if (usesApple) {
            fetchingToken = true
            val failure = viewModel.reauthenticateWithApple(apple)
            fetchingToken = false
            if (failure == null) Reauthentication.Apple else null.also { tokenError = errorText(failure, usesPassword, usesApple)?.let { getString(it) } }
        } else {
            fetchingToken = true
            val token = google.getIdToken()
            fetchingToken = false
            when (token) {
                is GoogleTokenResult.Success -> Reauthentication.Google(token.idToken, token.accessToken)
                GoogleTokenResult.Cancelled -> null
                GoogleTokenResult.NotConfigured -> null.also { tokenError = getString(Res.string.auth_google_not_configured) }
                is GoogleTokenResult.Error -> null.also { tokenError = token.message }
            }
        }
        // The session ends on success, so this screen is gone by then: the message outlives it.
        proof?.let {
            val done = getString(Res.string.delete_account_done)
            viewModel.deleteAccount(it) { actions.showToast(done) }
        }
    }

    SubScreen(Res.string.delete_account_title, back) {
        Block {
            Text(stringResource(Res.string.delete_account_removed_heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Body(stringResource(Res.string.delete_account_removed_body), Modifier.padding(top = 4.dp))
        }
        Block {
            Text(stringResource(Res.string.delete_account_kept_heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Body(stringResource(Res.string.delete_account_kept_body), Modifier.padding(top = 4.dp))
        }

        if (openBalances.isNotEmpty()) {
            Heading(Res.string.delete_account_blocked_heading)
            Body(stringResource(Res.string.delete_account_blocked_body))
            Block {
                openBalances.forEach { debt -> OpenBalance(debt, uiState) }
            }
            return@SubScreen
        }

        Heading(Res.string.delete_account_confirm_heading)
        if (usesPassword) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; tokenError = null; viewModel.clearDeletionResult() },
                label = { Text(stringResource(Res.string.delete_account_password_label)) },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
            )
        } else {
            Body(stringResource(if (usesApple) Res.string.delete_account_apple_body else Res.string.delete_account_google_body))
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
                Text(stringResource(Res.string.delete_account_progress), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = { confirming = true },
            enabled = !busy && (!usesPassword || password.isNotEmpty()),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(Res.string.delete_account_button)) }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(Res.string.delete_account_dialog_title)) },
            text = { Text(stringResource(Res.string.delete_account_dialog_body)) },
            confirmButton = {
                // Standard Material dialog actions: text buttons, the destructive one in the error colour.
                TextButton(
                    onClick = { confirming = false; delete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(Res.string.delete_account_dialog_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(Res.string.delete_account_dialog_cancel)) }
            },
        )
    }
}

private fun errorText(result: AccountDeletionResult, usesPassword: Boolean, usesApple: Boolean): StringResource? = when (result) {
    AccountDeletionResult.Done, is AccountDeletionResult.Blocked -> null
    AccountDeletionResult.NotSynced -> Res.string.delete_account_err_not_synced
    AccountDeletionResult.NeedsReauth -> when {
        usesPassword -> Res.string.delete_account_err_password
        usesApple -> Res.string.delete_account_err_apple
        else -> Res.string.delete_account_err_google
    }
    is AccountDeletionResult.Failed -> when {
        result.dataRemoved -> Res.string.delete_account_err_partial
        result.error == PasswordChangeError.OFFLINE -> Res.string.delete_account_err_offline
        result.error == PasswordChangeError.TOO_MANY_REQUESTS -> Res.string.delete_account_err_too_many
        else -> Res.string.delete_account_err_other
    }
}

/** "You owe Sarah Chen $12.00" over "In Trip to Tokyo" (or "Outside groups"), read as one. */
@Composable
private fun OpenBalance(debt: Debt, uiState: SplitwiseUiState) {
    val someone = stringResource(Res.string.delete_account_someone)
    fun name(id: String) = uiState.displayMembers.find { it.id == id }?.name ?: someone
    val amount = Formatters.money(debt.amount)
    val line = if (debt.fromMemberId == uiState.currentUser?.id) {
        stringResource(Res.string.delete_account_you_owe, name(debt.toMemberId), amount)
    } else {
        stringResource(Res.string.delete_account_owes_you, name(debt.fromMemberId), amount)
    }
    val group = debt.groupId?.let { id -> uiState.groups.find { it.group.id == id }?.group?.name }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(line, style = MaterialTheme.typography.bodyLarge)
        Body(group?.let { stringResource(Res.string.delete_account_in_group, it) } ?: stringResource(Res.string.delete_account_direct))
    }
}
