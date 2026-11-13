package com.example.splitwise.ui.account

import com.example.splitwise.data.JoinLinks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import com.example.splitwise.data.settings.ReauthFailedException
import com.example.splitwise.data.settings.RecentSignInRequiredException
import com.example.splitwise.data.sync.OfflineException
import com.example.splitwise.ui.main.GlassIconButton
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.splitwise.R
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
import java.text.DateFormat
import java.util.Date

/** Device-local preferences; the activity provides the persisted instance, tests and previews get in-memory. */
val LocalAppPreferences = compositionLocalOf { AppPreferences() }

@Composable
private fun SubScreen(@StringRes title: Int, onBack: () -> Unit, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    val topBarHaze = remember { HazeState() }
    Scaffold(
        topBar = {
            GlassTopAppBar(
                hazeState = topBarHaze,
                scrolled = scroll.canScrollBackward,
                title = { Text(stringResource(title), Modifier.semantics { heading() }) },
                navigationIcon = {
                    GlassIconButton(onClick = onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.acct_back))
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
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
private fun Heading(@StringRes text: Int) =
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

/** Grouped settings content: flat block on surfaceContainerLow. */
@Composable
private fun Block(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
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
    val saved = stringResource(R.string.acct_saved)
    val failed = stringResource(R.string.acct_save_failed)
    val clean = cleanProfileName(name)
    // The private phone number: the saved one (E.164, "" for none) once loaded, null until then; editable after that.
    var savedPhone by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf("") }
    var phoneError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        viewModel.loadPhone().fold(
            onSuccess = { savedPhone = it.orEmpty(); phone = it.orEmpty() },
            onFailure = { phoneError = it.message ?: failed },
        )
    }
    val nameChanged = clean != member.name
    val phoneChanged = savedPhone != null && phone.trim() != savedPhone

    SubScreen(R.string.acct_profile_title, onBack) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.acct_profile_name_label)) },
            isError = clean == null,
            supportingText = { if (clean == null) Text(stringResource(R.string.acct_profile_name_error)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Block {
            Text(stringResource(R.string.acct_profile_email_label), style = MaterialTheme.typography.labelMedium)
            Text(member.email, style = MaterialTheme.typography.bodyLarge)
            Body(stringResource(if (verified) R.string.acct_profile_verified else R.string.acct_profile_not_verified))
        }
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it; phoneError = null },
            label = { Text(stringResource(R.string.acct_profile_phone_label)) },
            enabled = savedPhone != null,
            isError = phoneError != null,
            supportingText = {
                Text(
                    phoneError ?: stringResource(R.string.acct_profile_phone_body),
                    modifier = if (phoneError != null) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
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
                        onFailure = { phoneError = it.message ?: failed },
                    )
                    val nameFailure = nameResult?.exceptionOrNull()
                    when {
                        nameFailure != null -> showMessage(nameFailure.message ?: failed)
                        phoneResult?.isFailure != true -> showMessage(saved)
                    }
                }
            },
            enabled = clean != null && (nameChanged || phoneChanged) && !saving,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.acct_save)) }
    }
}

// ---- Default currency ----

@Composable
fun DefaultCurrencyScreen(member: Member, viewModel: SplitwiseViewModel, onBack: () -> Unit, showMessage: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.acct_save_failed)
    SubScreen(R.string.acct_currency_title, onBack) {
        Body(stringResource(R.string.acct_currency_body))
        Block(Modifier.selectableGroup()) {
            Currencies.supported.forEach { currency ->
                RadioRow(currency.code, selected = currency == member.preferredCurrency) {
                    scope.launch {
                        viewModel.updateDefaultCurrency(currency.code).onFailure { showMessage(it.message ?: failed) }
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
    val context = LocalContext.current
    SubScreen(R.string.acct_appearance_title, onBack) {
        Heading(R.string.acct_theme_heading)
        Block(Modifier.selectableGroup()) {
            listOf(
                ThemeMode.SYSTEM to R.string.acct_theme_system,
                ThemeMode.LIGHT to R.string.acct_theme_light,
                ThemeMode.DARK to R.string.acct_theme_dark,
            ).forEach { (option, label) ->
                RadioRow(stringResource(label), selected = mode == option) { preferences.setThemeMode(option) }
            }
        }
        Body(stringResource(R.string.acct_theme_note))

        Heading(R.string.acct_language_heading)
        Text(stringResource(R.string.acct_language_follows_device), style = MaterialTheme.typography.bodyLarge)
        Body(stringResource(R.string.acct_language_only_english))
        // ponytail: no AppCompat dependency, so no in-app picker; the system per-app language screen (API 33+) is the only switch.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            OutlinedButton(onClick = {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (_: ActivityNotFoundException) {
                    // No handler on this device; the text above already explains the current behaviour.
                }
            }) { Text(stringResource(R.string.acct_language_open_settings)) }
        }
    }
}

// ---- Security ----

@StringRes
fun PasswordChangeError.messageRes(): Int = when (this) {
    PasswordChangeError.WRONG_PASSWORD -> R.string.acct_password_err_wrong
    PasswordChangeError.WEAK_PASSWORD -> R.string.acct_password_err_weak
    PasswordChangeError.TOO_MANY_REQUESTS -> R.string.acct_password_err_too_many
    PasswordChangeError.OFFLINE -> R.string.acct_password_err_offline
    PasswordChangeError.NOT_PASSWORD_ACCOUNT, PasswordChangeError.OTHER -> R.string.acct_password_err_other
}

@Composable
fun SecurityScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit, onSignOut: () -> Unit, showMessage: (String) -> Unit) {
    val info = remember { viewModel.securityInfo() }
    SubScreen(R.string.acct_security_title, onBack) {
        Heading(R.string.acct_password_heading)
        if (info.usesPassword) {
            ChangePasswordForm(viewModel, showMessage)
        } else {
            Text(stringResource(R.string.acct_google_only), style = MaterialTheme.typography.bodyLarge)
            Body(stringResource(R.string.acct_google_only_body))
        }

        Heading(R.string.acct_sessions_heading)
        ThisDevice(info)
        Body(stringResource(R.string.acct_sessions_note))
        OutlinedButton(onClick = onSignOut, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.acct_sign_out_device))
        }
    }
}

@Composable
private fun ThisDevice(info: SecurityInfo) {
    val method = stringResource(if (info.usesPassword) R.string.acct_sessions_method_password else R.string.acct_sessions_method_google)
    Block {
        Text(stringResource(R.string.acct_sessions_this_device), style = MaterialTheme.typography.bodyLarge)
        Body(stringResource(R.string.acct_sessions_method, method))
        info.lastSignInAt?.let {
            val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
            Body(stringResource(R.string.acct_sessions_last_sign_in, time))
        }
    }
}

@Composable
private fun ChangePasswordForm(viewModel: SplitwiseViewModel, showMessage: (String) -> Unit) {
    // Plain remember, not rememberSaveable: passwords must not land in saved instance state.
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val changed = stringResource(R.string.acct_password_changed)

    @Composable
    fun field(label: Int, value: String, onChange: (String) -> Unit) = OutlinedTextField(
        value = value,
        onValueChange = { onChange(it); error = null },
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    field(R.string.acct_password_current, current) { current = it }
    field(R.string.acct_password_new, new) { new = it }
    field(R.string.acct_password_confirm, confirm) { confirm = it }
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
                error = R.string.acct_password_mismatch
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
    ) { Text(stringResource(R.string.acct_password_change)) }
}

// ---- Privacy & data ----

@Composable
fun PrivacyScreen(viewModel: SplitwiseViewModel, onBack: () -> Unit) {
    SubScreen(R.string.acct_privacy_title, onBack) {
        listOf(
            R.string.acct_privacy_profile_heading to R.string.acct_privacy_profile_body,
            R.string.acct_privacy_ledger_heading to R.string.acct_privacy_ledger_body,
            R.string.acct_privacy_deleted_heading to R.string.acct_privacy_deleted_body,
            R.string.acct_privacy_device_heading to R.string.acct_privacy_device_body,
        ).forEach { (heading, body) ->
            Block {
                Text(stringResource(heading), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Body(stringResource(body), Modifier.padding(top = 4.dp))
            }
        }
        val context = LocalContext.current
        OutlinedButton(
            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL))) } },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.acct_privacy_policy)) }
        // Shown as disabled rather than faked.
        OutlinedButton(onClick = {}, enabled = false, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Text("${stringResource(R.string.acct_privacy_export)} (${stringResource(R.string.acct_coming_soon)})")
        }
        Heading(R.string.acct_delete_heading)
        DeleteAccountForm(viewModel)
    }
}

/** Also the Play listing's privacy policy link (hosting/public/privacy/). */
private val PRIVACY_POLICY_URL = "${JoinLinks.HOME}/privacy/"

/** Play's account-deletion requirement. On success the session signs out, which leaves the signed-in shell. */
@Composable
private fun DeleteAccountForm(viewModel: SplitwiseViewModel) {
    val usesPassword = remember { viewModel.securityInfo().usesPassword }
    // Plain remember, not rememberSaveable: passwords must not land in saved instance state.
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Body(stringResource(R.string.acct_delete_body))
    if (usesPassword) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; error = null },
            label = { Text(stringResource(R.string.acct_delete_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    error?.let {
        Text(
            stringResource(it),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    OutlinedButton(
        onClick = { confirming = true },
        enabled = (!usesPassword || password.isNotEmpty()) && !busy,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.acct_privacy_delete)) }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirming = false },
            title = { Text(stringResource(R.string.acct_delete_confirm_title)) },
            text = { Text(stringResource(R.string.acct_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        busy = true
                        scope.launch {
                            viewModel.deleteAccount(password).onFailure { e ->
                                error = when (e) {
                                    is ReauthFailedException -> e.error.messageRes()
                                    is RecentSignInRequiredException -> R.string.acct_delete_recent_sign_in
                                    is OfflineException -> R.string.acct_delete_offline
                                    else -> R.string.acct_delete_failed
                                }
                                confirming = false
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(if (busy) R.string.acct_delete_deleting else R.string.acct_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }, enabled = !busy) { Text(stringResource(R.string.acct_delete_cancel)) }
            },
        )
    }
}
