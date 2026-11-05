package com.example.splitwise.ui.account

import com.example.splitwise.data.firebase.userMessage
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.autofill.ContentType
import com.example.splitwise.ui.platform.autofillImeOptions
import com.example.splitwise.ui.main.GlassIconButton
import com.example.splitwise.ui.format.Formatters
import org.jetbrains.compose.resources.StringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.example.splitwise.ui.main.GlassTopAppBar
import com.example.splitwise.ui.main.LocalBottomGlassPadding
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import com.example.splitwise.ui.platform.LocalPlatformActions
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.acct_appearance_title
import com.example.splitwise.resources.acct_back
import com.example.splitwise.resources.acct_currency_body
import com.example.splitwise.resources.acct_currency_title
import com.example.splitwise.resources.acct_apple_only
import com.example.splitwise.resources.acct_apple_only_body
import com.example.splitwise.resources.acct_google_only
import com.example.splitwise.resources.acct_google_only_body
import com.example.splitwise.resources.acct_language_follows_device
import com.example.splitwise.resources.acct_language_heading
import com.example.splitwise.resources.acct_language_only_english
import com.example.splitwise.resources.acct_language_open_settings
import com.example.splitwise.resources.acct_password_change
import com.example.splitwise.resources.acct_password_changed
import com.example.splitwise.resources.acct_password_confirm
import com.example.splitwise.resources.acct_password_current
import com.example.splitwise.resources.acct_password_err_offline
import com.example.splitwise.resources.acct_password_err_other
import com.example.splitwise.resources.acct_password_err_too_many
import com.example.splitwise.resources.acct_password_err_weak
import com.example.splitwise.resources.acct_password_err_wrong
import com.example.splitwise.resources.acct_password_heading
import com.example.splitwise.resources.acct_password_mismatch
import com.example.splitwise.resources.acct_password_new
import com.example.splitwise.resources.acct_privacy_delete
import com.example.splitwise.resources.acct_privacy_deleted_body
import com.example.splitwise.resources.acct_privacy_deleted_heading
import com.example.splitwise.resources.acct_privacy_device_body
import com.example.splitwise.resources.acct_privacy_device_heading
import com.example.splitwise.resources.acct_privacy_ledger_body
import com.example.splitwise.resources.acct_privacy_ledger_heading
import com.example.splitwise.resources.acct_privacy_policy
import com.example.splitwise.resources.acct_privacy_policy_url
import com.example.splitwise.resources.acct_privacy_profile_body
import com.example.splitwise.resources.acct_privacy_profile_heading
import com.example.splitwise.resources.acct_privacy_title
import com.example.splitwise.resources.acct_profile_email_label
import com.example.splitwise.resources.acct_profile_name_error
import com.example.splitwise.resources.acct_profile_name_label
import com.example.splitwise.resources.acct_profile_not_verified
import com.example.splitwise.resources.acct_profile_phone_body
import com.example.splitwise.resources.acct_profile_phone_label
import com.example.splitwise.resources.acct_profile_title
import com.example.splitwise.resources.acct_profile_verified
import com.example.splitwise.resources.acct_save
import com.example.splitwise.resources.acct_save_failed
import com.example.splitwise.resources.acct_saved
import com.example.splitwise.resources.acct_security_title
import com.example.splitwise.resources.acct_sessions_heading
import com.example.splitwise.resources.acct_sessions_last_sign_in
import com.example.splitwise.resources.acct_sessions_method
import com.example.splitwise.resources.acct_sessions_method_apple
import com.example.splitwise.resources.acct_sessions_method_google
import com.example.splitwise.resources.acct_sessions_method_password
import com.example.splitwise.resources.acct_sessions_note
import com.example.splitwise.resources.acct_sessions_this_device
import com.example.splitwise.resources.acct_sign_out_device
import com.example.splitwise.resources.acct_theme_dark
import com.example.splitwise.resources.acct_theme_heading
import com.example.splitwise.resources.acct_theme_light
import com.example.splitwise.resources.acct_theme_note
import com.example.splitwise.resources.acct_theme_system
import com.example.splitwise.resources.delete_account_entry_body
import com.example.splitwise.resources.delete_account_open
import com.example.splitwise.data.SessionState
import com.example.splitwise.data.model.Member
import com.example.splitwise.data.settings.AppPreferences
import com.example.splitwise.data.settings.PROFILE_NAME_MAX
import com.example.splitwise.data.settings.PasswordChangeError
import com.example.splitwise.data.settings.PasswordChangeResult
import com.example.splitwise.data.settings.SecurityInfo
import com.example.splitwise.data.settings.ThemeMode
import com.example.splitwise.data.settings.cleanProfileName
import com.example.splitwise.data.settings.preferredCurrency
import com.example.splitwise.domain.money.Currencies
import com.example.splitwise.ui.SplitwiseViewModel
import kotlinx.coroutines.launch

/** Device-local preferences; the activity provides the persisted instance, tests and previews get in-memory. */
val LocalAppPreferences = compositionLocalOf { AppPreferences() }

@Composable
internal fun SubScreen(title: StringResource, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.acct_back))
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                // The keyboard shrinks the scrolling viewport, which keeps the focused field in sight above it.
                .imePadding()
                .consumeWindowInsets(padding)
                .hazeSource(topBarHaze)
                .verticalScroll(scroll)
                .padding(padding)
                .padding(bottom = LocalBottomGlassPadding.current)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Composable
internal fun Heading(text: StringResource) =
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )

@Composable
internal fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

/** Grouped settings content: flat block on surfaceContainerLow. */
@Composable
internal fun Block(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(12.dp),
        content = content,
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

// ---- Profile ----

@Composable
fun ProfileScreen(
    member: Member,
    viewModel: SplitwiseViewModel,
    onBack: () -> Unit,
    showMessage: (String) -> Unit,
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val verified = (session as? SessionState.SignedIn)?.isEmailVerified == true
    var name by rememberSaveable { mutableStateOf(member.name) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val saved = stringResource(Res.string.acct_saved)
    val failed = stringResource(Res.string.acct_save_failed)
    val clean = cleanProfileName(name)
    // The private phone number: the saved one (E.164, "" for none) once loaded, null until then; editable after that.
    var savedPhone by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        viewModel.loadPhone().fold(
            onSuccess = { savedPhone = it.orEmpty(); phone = it.orEmpty() },
            onFailure = { phoneError = it.userMessage ?: failed },
        )
    }
    val nameChanged = clean != member.name
    val phoneChanged = savedPhone != null && phone.trim() != savedPhone

    SubScreen(Res.string.acct_profile_title, onBack) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.acct_profile_name_label)) },
            isError = clean == null,
            supportingText = { if (clean == null) Text(stringResource(Res.string.acct_profile_name_error)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(platformImeOptions = autofillImeOptions(ContentType.PersonFullName)),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.PersonFullName },
        )
        Block {
            Text(stringResource(Res.string.acct_profile_email_label), style = MaterialTheme.typography.labelMedium)
            Text(member.email, style = MaterialTheme.typography.bodyLarge)
            Body(stringResource(if (verified) Res.string.acct_profile_verified else Res.string.acct_profile_not_verified))
        }
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it; phoneError = null },
            label = { Text(stringResource(Res.string.acct_profile_phone_label)) },
            enabled = savedPhone != null,
            isError = phoneError != null,
            supportingText = {
                Text(
                    phoneError ?: stringResource(Res.string.acct_profile_phone_body),
                    modifier = if (phoneError != null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.PhoneNumber },
        )
        Button(
            onClick = {
                saving = true
                scope.launch {
                    val nameResult = if (nameChanged) viewModel.updateProfile(name) else null
                    // Saved as E.164 ("0300 1234567" -> "+923001234567"); a number another account uses fails here.
                    val phoneResult = if (phoneChanged) viewModel.updatePhone(phone) else null
                    saving = false
                    phoneResult?.fold(
                        onSuccess = { savedPhone = it.orEmpty(); phone = it.orEmpty() },
                        onFailure = { phoneError = it.userMessage ?: failed },
                    )
                    val nameFailure = nameResult?.exceptionOrNull()
                    when {
                        nameFailure != null -> showMessage(nameFailure.userMessage ?: failed)
                        phoneResult?.isFailure != true -> showMessage(saved)
                    }
                }
            },
            enabled = clean != null && (nameChanged || phoneChanged) && !saving,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(Res.string.acct_save)) }
    }
}

// ---- Default currency ----

@Composable
fun DefaultCurrencyScreen(member: Member, viewModel: SplitwiseViewModel, onBack: () -> Unit, showMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.acct_save_failed)
    SubScreen(Res.string.acct_currency_title, onBack) {
        Body(stringResource(Res.string.acct_currency_body))
        Block(Modifier.selectableGroup()) {
            Currencies.supported.forEach { currency ->
                RadioRow(currency.code, selected = currency == member.preferredCurrency) {
                    scope.launch {
                        viewModel.updateDefaultCurrency(currency.code).onFailure { showMessage(it.userMessage ?: failed) }
                    }
                }
            }
        }
    }
}

// ---- Appearance ----

@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val preferences = LocalAppPreferences.current
    val mode by preferences.themeMode.collectAsStateWithLifecycle()
    val actions = LocalPlatformActions.current
    SubScreen(Res.string.acct_appearance_title, onBack) {
        Heading(Res.string.acct_theme_heading)
        Block(Modifier.selectableGroup()) {
            listOf(
                ThemeMode.SYSTEM to Res.string.acct_theme_system,
                ThemeMode.LIGHT to Res.string.acct_theme_light,
                ThemeMode.DARK to Res.string.acct_theme_dark,
            ).forEach { (option, label) ->
                RadioRow(stringResource(label), selected = mode == option) { preferences.setThemeMode(option) }
            }
        }
        Body(stringResource(Res.string.acct_theme_note))

        Heading(Res.string.acct_language_heading)
        Text(stringResource(Res.string.acct_language_follows_device), style = MaterialTheme.typography.bodyLarge)
        Body(stringResource(Res.string.acct_language_only_english))
        // No in-app picker: the system's per-app language screen is the only switch.
        if (actions.hasLanguageSettings) {
            OutlinedButton(onClick = actions::openLanguageSettings) { Text(stringResource(Res.string.acct_language_open_settings)) }
        }
    }
}

// ---- Security ----

fun PasswordChangeError.messageRes(): StringResource = when (this) {
    PasswordChangeError.WRONG_PASSWORD -> Res.string.acct_password_err_wrong
    PasswordChangeError.WEAK_PASSWORD -> Res.string.acct_password_err_weak
    PasswordChangeError.TOO_MANY_REQUESTS -> Res.string.acct_password_err_too_many
    PasswordChangeError.OFFLINE -> Res.string.acct_password_err_offline
    PasswordChangeError.NOT_PASSWORD_ACCOUNT, PasswordChangeError.OTHER -> Res.string.acct_password_err_other
}

@Composable
fun SecurityScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit, onSignOut: () -> Unit, showMessage: (String) -> Unit) {
    val info = remember { viewModel.securityInfo() }
    SubScreen(Res.string.acct_security_title, onBack) {
        Heading(Res.string.acct_password_heading)
        if (info.usesPassword) {
            ChangePasswordForm(viewModel, showMessage)
        } else {
            Text(stringResource(if (info.usesApple) Res.string.acct_apple_only else Res.string.acct_google_only), style = MaterialTheme.typography.bodyLarge)
            Body(stringResource(if (info.usesApple) Res.string.acct_apple_only_body else Res.string.acct_google_only_body))
        }

        Heading(Res.string.acct_sessions_heading)
        ThisDevice(info)
        Body(stringResource(Res.string.acct_sessions_note))
        OutlinedButton(onClick = onSignOut, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.acct_sign_out_device))
        }
    }
}

@Composable
private fun ThisDevice(info: SecurityInfo) {
    val method = stringResource(
        when {
            info.usesPassword -> Res.string.acct_sessions_method_password
            info.usesApple -> Res.string.acct_sessions_method_apple
            else -> Res.string.acct_sessions_method_google
        }
    )
    Block {
        Text(stringResource(Res.string.acct_sessions_this_device), style = MaterialTheme.typography.bodyLarge)
        Body(stringResource(Res.string.acct_sessions_method, method))
        info.lastSignInAt?.let {
            val time = Formatters.dateTime(it)
            Body(stringResource(Res.string.acct_sessions_last_sign_in, time))
        }
    }
}

@Composable
private fun ChangePasswordForm(viewModel: SplitwiseViewModel, showMessage: (String) -> Unit) {
    // Plain remember, not rememberSaveable: passwords must not land in saved instance state.
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<StringResource?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val changed = stringResource(Res.string.acct_password_changed)

    @Composable
    fun field(label: StringResource, value: String, autofill: ContentType, onChange: (String) -> Unit) = OutlinedTextField(
        value = value,
        onValueChange = { onChange(it); error = null },
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, platformImeOptions = autofillImeOptions(autofill)),
        modifier = Modifier.fillMaxWidth().semantics { contentType = autofill },
    )
    field(Res.string.acct_password_current, current, ContentType.Password) { current = it }
    field(Res.string.acct_password_new, new, ContentType.NewPassword) { new = it }
    field(Res.string.acct_password_confirm, confirm, ContentType.NewPassword) { confirm = it }
    error?.let {
        Text(
            stringResource(it),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Button(
        onClick = {
            if (new != confirm) {
                error = Res.string.acct_password_mismatch
                return@Button
            }
            busy = true
            scope.launch {
                when (val result = viewModel.changePassword(current, new)) {
                    PasswordChangeResult.Success -> {
                        current = ""; new = ""; confirm = ""
                        showMessage(changed)
                    }
                    is PasswordChangeResult.Failure -> error = result.error.messageRes()
                }
                busy = false
            }
        },
        enabled = current.isNotEmpty() && new.isNotEmpty() && !busy,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(Res.string.acct_password_change)) }
}

// ---- Privacy & data ----

@Composable
fun PrivacyScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit) {
    // The deletion flow replaces this screen; its back returns here.
    var deleting by rememberSaveable { mutableStateOf(false) }
    if (deleting) return DeleteAccountScreen(viewModel, onBack = { deleting = false })
    val actions = LocalPlatformActions.current
    val privacyUrl = stringResource(Res.string.acct_privacy_policy_url)

    fun openUrl(url: String) {
        actions.openUrl(url)
    }

    SubScreen(Res.string.acct_privacy_title, onBack) {
        listOf(
            Res.string.acct_privacy_profile_heading to Res.string.acct_privacy_profile_body,
            Res.string.acct_privacy_ledger_heading to Res.string.acct_privacy_ledger_body,
            Res.string.acct_privacy_deleted_heading to Res.string.acct_privacy_deleted_body,
            Res.string.acct_privacy_device_heading to Res.string.acct_privacy_device_body,
        ).forEach { (heading, body) ->
            Block {
                Text(stringResource(heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Body(stringResource(body), Modifier.padding(top = 4.dp))
            }
        }
        OutlinedButton(
            onClick = { openUrl(privacyUrl) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.acct_privacy_policy))
        }
        Block {
            Text(stringResource(Res.string.acct_privacy_delete), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Body(stringResource(Res.string.delete_account_entry_body), Modifier.padding(top = 4.dp))
            OutlinedButton(
                onClick = { deleting = true },
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(stringResource(Res.string.delete_account_open))
            }
        }
    }
}
