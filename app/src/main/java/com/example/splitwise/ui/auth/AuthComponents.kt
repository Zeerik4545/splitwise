package com.example.splitwise.ui.auth

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.splitwise.R
import com.example.splitwise.data.AuthResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal object AuthTags {
    const val NAME = "auth_name"
    const val EMAIL = "auth_email"
    const val PASSWORD = "auth_password"
    const val SUBMIT = "auth_submit"
    const val GOOGLE = "auth_google"
    const val FORM_MESSAGE = "auth_form_message"
    const val RESEND = "auth_resend"
}

private val EmailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Client-side mirror of PLAN §5 "plausible email"; the server stays the source of truth. */
@StringRes
internal fun emailError(email: String): Int? = when {
    email.isBlank() -> R.string.auth_error_email_required
    !EmailPattern.matches(email.trim()) -> R.string.auth_error_email_invalid
    else -> null
}

internal fun AuthResult.errorMessage(): String? = (this as? AuthResult.Error)?.message

/** Tracks which action (if any) is running so a screen can show progress and ignore double taps. */
@Stable
internal class BusyState(private val scope: CoroutineScope) {
    var running by mutableStateOf<String?>(null)
        private set
    val isBusy: Boolean get() = running != null

    fun launch(action: String, block: suspend () -> Unit) {
        if (running != null) return
        running = action
        scope.launch {
            try {
                block()
            } finally {
                running = null
            }
        }
    }
}

@Composable
internal fun rememberBusyState(): BusyState {
    val scope = rememberCoroutineScope()
    return remember(scope) { BusyState(scope) }
}

@Composable
internal fun AuthScaffold(
    title: String,
    modifier: Modifier = Modifier,
    @DrawableRes illustration: Int? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (illustration != null) {
            Image(
                painter = painterResource(illustration),
                contentDescription = null, // decorative: the headline carries the meaning
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
internal fun EmailField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes error: Int?,
    enabled: Boolean,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.auth_email_label)) },
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AuthTags.EMAIL)
            .semantics { contentType = ContentType.EmailAddress },
    )
}

@Composable
internal fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes error: Int?,
    enabled: Boolean,
    isNewPassword: Boolean,
    onDone: () -> Unit,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.auth_password_label)) },
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(stringResource(error)) } }
            isNewPassword -> { { Text(stringResource(R.string.auth_password_hint)) } }
            else -> null
        },
        singleLine = true,
        enabled = enabled,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.auth_hide_password else R.string.auth_show_password
                    ),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AuthTags.PASSWORD)
            .semantics { contentType = if (isNewPassword) ContentType.NewPassword else ContentType.Password },
    )
}

/** Form-level message (server error or status), announced politely by TalkBack. */
@Composable
internal fun FormMessage(message: String?, isError: Boolean = true) {
    if (message == null) return
    Text(
        text = message,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AuthTags.FORM_MESSAGE)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Primary (filled) or secondary (outlined) button that shows a spinner while its action runs. */
@Composable
internal fun ProgressButton(
    text: String,
    inProgress: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inProgress) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(text)
        }
    }
    if (outlined) {
        OutlinedButton(
            onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth(),
            // Ink label: the muted default read as disabled next to the filled primary button.
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) { content() }
    } else {
        Button(onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth()) { content() }
    }
}
