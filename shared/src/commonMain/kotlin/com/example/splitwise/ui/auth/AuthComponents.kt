package com.example.splitwise.ui.auth

import com.example.splitwise.ui.platform.autofillImeOptions
import com.example.splitwise.ui.platform.SystemBarStyle
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import com.example.splitwise.theme.Ink
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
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
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import org.jetbrains.compose.resources.stringResource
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
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.auth_email_label
import com.example.splitwise.resources.auth_error_email_invalid
import com.example.splitwise.resources.auth_error_email_required
import com.example.splitwise.resources.auth_hide_password
import com.example.splitwise.resources.auth_or
import com.example.splitwise.resources.auth_password_hint
import com.example.splitwise.resources.auth_password_label
import com.example.splitwise.resources.auth_show_password
import com.example.splitwise.data.AuthResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

object AuthTags {
    const val NAME = "auth_name"
    const val EMAIL = "auth_email"
    const val PASSWORD = "auth_password"
    const val SUBMIT = "auth_submit"
    const val GOOGLE = "auth_google"
    const val APPLE = "auth_apple"
    const val FORM_MESSAGE = "auth_form_message"
    const val RESEND = "auth_resend"
}

private val EmailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

/** Client-side mirror of PLAN §5 "plausible email"; the server stays the source of truth. */
fun emailError(email: String): StringResource? = when {
    email.isBlank() -> Res.string.auth_error_email_required
    !EmailPattern.matches(email.trim()) -> Res.string.auth_error_email_invalid
    else -> null
}

fun AuthResult.errorMessage(): String? = (this as? AuthResult.Error)?.message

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

/**
 * Auth screen frame: the ink ground with the metro map, the lockup, and the form on one glass card.
 * [hero] (sign in) shows the full lockup with the tagline; it drops to the compact one at 150%+ font or under 340dp.
 * Everything scrolls, so a large font or the keyboard never clips the form.
 */
@Composable
internal fun AuthScaffold(
    title: String,
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hazeState = remember { HazeState() }
    val animate = rememberFirstBackdrop()
    // Light status- and navigation-bar icons while the ink ground shows, in both themes; restored on leave.
    SystemBarStyle(lightIcons = true)
    BoxWithConstraints(modifier.fillMaxSize().background(Ink)) {
        val fullLockup = hero && LocalDensity.current.fontScale < 1.5f && maxWidth >= 340.dp
        val skyline = fullLockup && maxHeight >= 600.dp
        val skylineBase = maxHeight * 0.34f // just above the card top on common phones; under the card it blurs
        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
            if (skyline) Skyline(Modifier.height(skylineBase))
            LineMap(animate, Modifier.fillMaxSize())
        }
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        Column(
            modifier = Modifier
                .fillMaxSize()
                // The keyboard shrinks the scrolling viewport, which keeps the focused field in sight above it.
                .imePadding()
                .verticalScroll(rememberScrollState())
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                // Fill the viewport so the card sits at the bottom with the map showing above it; taller content scrolls.
                .heightIn(min = maxHeight - 48.dp - insets.calculateTopPadding() - insets.calculateBottomPadding()),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Lockup(fullLockup, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 24.dp).entrance(animate, rise = 8))
            GlassCard(hazeState, Modifier.entrance(animate, rise = 16)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                content()
            }
        }
    }
}

/** "or" between the primary action and Google / Apple sign-in. */
@Composable
internal fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(Res.string.auth_or), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Field colours on the glass card: the unfocused border uses onSurfaceVariant (>= 3:1 on the card in both themes). */
@Composable
internal fun authFieldColors() = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun EmailField(
    value: String,
    onValueChange: (String) -> Unit,
    error: StringResource?,
    enabled: Boolean,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(Res.string.auth_email_label)) },
        leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        singleLine = true,
        enabled = enabled,
        colors = authFieldColors(),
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
    error: StringResource?,
    enabled: Boolean,
    isNewPassword: Boolean,
    onDone: () -> Unit,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    val autofill = if (isNewPassword) ContentType.NewPassword else ContentType.Password
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(Res.string.auth_password_label)) },
        leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(stringResource(error)) } }
            isNewPassword -> { { Text(stringResource(Res.string.auth_password_hint)) } }
            else -> null
        },
        singleLine = true,
        enabled = enabled,
        colors = authFieldColors(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(
                        if (visible) Res.string.auth_hide_password else Res.string.auth_show_password
                    ),
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            platformImeOptions = autofillImeOptions(autofill),
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(AuthTags.PASSWORD)
            .semantics { contentType = autofill },
    )
}

/** Form-level message (server error or status) in a tinted block with an icon, announced politely by TalkBack. */
@Composable
internal fun FormMessage(message: String?, isError: Boolean = true) {
    if (message == null) return
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(if (isError) scheme.errorContainer else scheme.secondaryContainer)
            .padding(12.dp)
            .testTag(AuthTags.FORM_MESSAGE)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val color = if (isError) scheme.onErrorContainer else scheme.onSecondaryContainer
        Icon(if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.Info, contentDescription = null, tint = color)
        Text(text = message, color = color, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Primary (filled) or secondary (outlined) button that shows a spinner while its action runs. [colors]: a filled
 * button's own colours; [tintIcon] draws [icon] (and the spinner) in the label colour, for a one-colour logo.
 */
@Composable
internal fun ProgressButton(
    text: String,
    inProgress: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    icon: Painter? = null,
    colors: ButtonColors? = null,
    tintIcon: Boolean = false,
) {
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tint = if (tintIcon) LocalContentColor.current else null
            if (inProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = tint ?: ProgressIndicatorDefaults.circularColor,
                    strokeWidth = 2.dp,
                )
            } else if (icon != null) {
                // The label names the action.
                Image(icon, contentDescription = null, modifier = Modifier.size(20.dp), colorFilter = tint?.let(ColorFilter::tint))
            }
            Text(text)
        }
    }
    if (outlined) {
        OutlinedButton(
            onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
            // Ink label: the muted default read as disabled next to the filled primary button.
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) { content() }
    } else {
        Button(
            onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = colors ?: ButtonDefaults.buttonColors(),
        ) { content() }
    }
}
