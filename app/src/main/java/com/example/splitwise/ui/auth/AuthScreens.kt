package com.example.splitwise.ui.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import com.example.splitwise.theme.Ink
import com.example.splitwise.theme.Signal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.AuthResult
import com.example.splitwise.data.SessionState
import kotlinx.coroutines.delay

private const val SUBMIT = "submit"
private const val GOOGLE = "google"
private const val RESEND = "resend"
internal const val RESEND_COOLDOWN_SECONDS = 60

/** Top-level gate: never renders sign-in UI while the session is still restoring. */
@Composable
fun SessionGate(
    sessionState: SessionState,
    signedOut: @Composable () -> Unit,
    unverified: @Composable (SessionState.SignedIn) -> Unit,
    signedIn: @Composable () -> Unit,
) {
    when (sessionState) {
        SessionState.Restoring -> LaunchScreen()
        SessionState.SignedOut -> signedOut()
        is SessionState.SignedIn -> if (sessionState.isEmailVerified) signedIn() else unverified(sessionState)
    }
}

/** Ink ground with the centred mark, continuing the system splash; a thin orange bar while the session restores. */
@Composable
fun LaunchScreen(modifier: Modifier = Modifier) {
    val restoring = stringResource(R.string.auth_restoring_session)
    LightSystemBarIcons()
    Column(
        modifier = modifier.fillMaxSize().background(Ink),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Lockup(hero = false)
        LinearProgressIndicator(
            color = Signal,
            trackColor = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.width(120.dp).semantics { contentDescription = restoring },
        )
    }
}

@Composable
fun SignInScreen(
    onSignIn: suspend (email: String, password: String) -> AuthResult,
    onGoogleSignIn: suspend () -> AuthResult,
    onCreateAccount: () -> Unit,
    onForgotPassword: (email: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = rememberBusyState()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var passwordError by remember { mutableStateOf<Int?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy.isBusy) return
        emailError = emailError(email)
        passwordError = if (password.isEmpty()) R.string.auth_error_password_required else null
        if (emailError != null || passwordError != null) return
        formError = null
        busy.launch(SUBMIT) { formError = onSignIn(email.trim(), password).errorMessage() }
    }

    AuthScaffold(title = stringResource(R.string.auth_sign_in_title), modifier = modifier, hero = true) {
        EmailField(
            value = email,
            onValueChange = { email = it; emailError = null },
            error = emailError,
            enabled = !busy.isBusy,
        )
        // Forgot password belongs to the password field: no card gap between them.
        Column(Modifier.fillMaxWidth()) {
            PasswordField(
                value = password,
                onValueChange = { password = it; passwordError = null },
                error = passwordError,
                enabled = !busy.isBusy,
                isNewPassword = false,
                onDone = ::submit,
            )
            TextButton(onClick = { onForgotPassword(email.trim()) }, enabled = !busy.isBusy, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.auth_forgot_password))
            }
        }
        FormMessage(formError)
        ProgressButton(
            text = stringResource(R.string.auth_sign_in_button),
            inProgress = busy.running == SUBMIT,
            enabled = !busy.isBusy,
            onClick = ::submit,
            modifier = Modifier.testTag(AuthTags.SUBMIT),
        )
        OrDivider()
        GoogleButton(busy, onGoogleSignIn) { formError = it }
        LinkRow(R.string.auth_no_account, R.string.auth_create_account_link, enabled = !busy.isBusy, onClick = onCreateAccount)
    }
}

@Composable
fun CreateAccountScreen(
    onSignUp: suspend (name: String, email: String, password: String) -> AuthResult,
    onGoogleSignIn: suspend () -> AuthResult,
    onSignInInstead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = rememberBusyState()
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var nameError by remember { mutableStateOf<Int?>(null) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var passwordError by remember { mutableStateOf<Int?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy.isBusy) return
        nameError = if (name.isBlank()) R.string.auth_error_name_required else null
        emailError = emailError(email)
        passwordError = if (password.length < 6) R.string.auth_error_password_too_short else null
        if (nameError != null || emailError != null || passwordError != null) return
        formError = null
        busy.launch(SUBMIT) { formError = onSignUp(name.trim(), email.trim(), password).errorMessage() }
    }

    AuthScaffold(title = stringResource(R.string.auth_create_account_title), modifier = modifier) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; nameError = null },
            label = { Text(stringResource(R.string.auth_name_label)) },
            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
            isError = nameError != null,
            supportingText = nameError?.let { { Text(stringResource(it)) } },
            singleLine = true,
            enabled = !busy.isBusy,
            colors = authFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AuthTags.NAME)
                .semantics { contentType = ContentType.PersonFullName },
        )
        EmailField(
            value = email,
            onValueChange = { email = it; emailError = null },
            error = emailError,
            enabled = !busy.isBusy,
        )
        PasswordField(
            value = password,
            onValueChange = { password = it; passwordError = null },
            error = passwordError,
            enabled = !busy.isBusy,
            isNewPassword = true,
            onDone = ::submit,
        )
        FormMessage(formError)
        ProgressButton(
            text = stringResource(R.string.auth_create_account_button),
            inProgress = busy.running == SUBMIT,
            enabled = !busy.isBusy,
            onClick = ::submit,
            modifier = Modifier.testTag(AuthTags.SUBMIT),
        )
        OrDivider()
        GoogleButton(busy, onGoogleSignIn) { formError = it }
        LinkRow(R.string.auth_have_account, R.string.auth_sign_in_link, enabled = !busy.isBusy, onClick = onSignInInstead)
    }
}

@Composable
fun ForgotPasswordScreen(
    initialEmail: String,
    onSendReset: suspend (email: String) -> Result<Unit>,
    onBackToSignIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = rememberBusyState()
    val failedMessage = stringResource(R.string.auth_reset_failed)
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var emailError by remember { mutableStateOf<Int?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var sentTo by rememberSaveable { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy.isBusy) return
        emailError = emailError(email)
        if (emailError != null) return
        formError = null
        val target = email.trim()
        // Neutral outcome either way the account exists; only transport failures are surfaced.
        busy.launch(SUBMIT) {
            if (onSendReset(target).isSuccess) sentTo = target else formError = failedMessage
        }
    }

    AuthScaffold(title = stringResource(R.string.auth_reset_title), modifier = modifier) {
        val sent = sentTo
        if (sent != null) {
            FormMessage(stringResource(R.string.auth_reset_sent, sent), isError = false)
        } else {
            Text(stringResource(R.string.auth_reset_body), style = MaterialTheme.typography.bodyMedium)
            EmailField(
                value = email,
                onValueChange = { email = it; emailError = null },
                error = emailError,
                enabled = !busy.isBusy,
                imeAction = ImeAction.Done,
                onDone = ::submit,
            )
            FormMessage(formError)
            ProgressButton(
                text = stringResource(R.string.auth_reset_button),
                inProgress = busy.running == SUBMIT,
                enabled = !busy.isBusy,
                onClick = ::submit,
                modifier = Modifier.testTag(AuthTags.SUBMIT),
            )
        }
        TextButton(onClick = onBackToSignIn, enabled = !busy.isBusy) {
            Text(stringResource(R.string.auth_back_to_sign_in))
        }
    }
}

@Composable
fun VerifyEmailScreen(
    email: String,
    onCheckVerified: suspend () -> Result<Boolean>,
    onResend: suspend () -> Result<Unit>,
    onUseDifferentAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val busy = rememberBusyState()
    var message by remember { mutableStateOf<Int?>(null) }
    var cooldown by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1_000)
            cooldown -= 1
        }
    }

    AuthScaffold(title = stringResource(R.string.auth_verify_title), modifier = modifier) {
        Text(stringResource(R.string.auth_verify_body, email), style = MaterialTheme.typography.bodyLarge)
        message?.let { FormMessage(stringResource(it, email), isError = it != R.string.auth_verify_resent) }
        ProgressButton(
            text = stringResource(R.string.auth_verify_check_button),
            inProgress = busy.running == SUBMIT,
            enabled = !busy.isBusy,
            onClick = {
                message = null
                busy.launch(SUBMIT) {
                    // When verified, the repository flips sessionState and the gate moves on.
                    onCheckVerified()
                        .onSuccess { verified -> if (!verified) message = R.string.auth_verify_not_yet }
                        .onFailure { message = R.string.auth_verify_check_failed }
                }
            },
            modifier = Modifier.testTag(AuthTags.SUBMIT),
        )
        ProgressButton(
            text = if (cooldown > 0) {
                stringResource(R.string.auth_verify_resend_cooldown, cooldown)
            } else {
                stringResource(R.string.auth_verify_resend_button)
            },
            inProgress = busy.running == RESEND,
            enabled = !busy.isBusy && cooldown == 0,
            outlined = true,
            onClick = {
                message = null
                busy.launch(RESEND) {
                    onResend()
                        .onSuccess {
                            message = R.string.auth_verify_resent
                            cooldown = RESEND_COOLDOWN_SECONDS
                        }
                        .onFailure { message = R.string.auth_verify_resend_failed }
                }
            },
            modifier = Modifier.testTag(AuthTags.RESEND),
        )
        TextButton(onClick = onUseDifferentAccount, enabled = !busy.isBusy) {
            Text(stringResource(R.string.auth_verify_use_different_account))
        }
    }
}

@Composable
private fun GoogleButton(busy: BusyState, onGoogleSignIn: suspend () -> AuthResult, onError: (String?) -> Unit) {
    ProgressButton(
        text = stringResource(R.string.auth_continue_with_google),
        inProgress = busy.running == GOOGLE,
        enabled = !busy.isBusy,
        outlined = true,
        icon = painterResource(R.drawable.ic_google_g), // official asset, Google sign-in branding kit
        onClick = {
            onError(null)
            busy.launch(GOOGLE) { onError(onGoogleSignIn().errorMessage()) }
        },
        modifier = Modifier.testTag(AuthTags.GOOGLE),
    )
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun LinkRow(@StringRes prompt: Int, @StringRes action: Int, enabled: Boolean, onClick: () -> Unit) {
    // FlowRow: at large font sizes the link wraps under the prompt instead of being squeezed.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(prompt), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(action)) }
    }
}
