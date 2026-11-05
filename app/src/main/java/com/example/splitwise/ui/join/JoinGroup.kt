package com.example.splitwise.ui.join

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.getString
import com.example.splitwise.resources.Res
import com.example.splitwise.resources.action_ok
import com.example.splitwise.resources.app_name
import com.example.splitwise.resources.common_state_retry
import com.example.splitwise.resources.error_unknown
import com.example.splitwise.resources.join_failed_title
import com.example.splitwise.resources.join_invalid_body
import com.example.splitwise.resources.join_invalid_title
import com.example.splitwise.resources.join_joined
import com.example.splitwise.resources.join_prompt_body
import com.example.splitwise.resources.join_prompt_join
import com.example.splitwise.resources.join_prompt_loading
import com.example.splitwise.resources.join_prompt_not_now
import com.example.splitwise.resources.join_prompt_title
import com.example.splitwise.resources.join_share_text
import com.example.splitwise.data.InvalidJoinLinkException
import com.example.splitwise.data.JoinLinks
import com.example.splitwise.data.JoinPreview
import com.example.splitwise.data.sync.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** `Join "<group>" on <app name> to split expenses: <url>`, for the share sheet, WhatsApp or SMS. */
suspend fun joinShareText(groupName: String, url: String): String =
    getString(Res.string.join_share_text, groupName, getString(Res.string.app_name), url)

/** Opens the Android share sheet with plain [text]. */
fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

/**
 * The join link waiting for a signed-in user. Kept in the "settings" prefs file so it survives sign-up,
 * email verification and process death; [clear] once the prompt has an outcome.
 */
class PendingJoin(private val prefs: KeyValueStore) {
    private val _token = MutableStateFlow(prefs.get(KEY))
    val token: StateFlow<String?> = _token.asStateFlow()

    /** [link] opened the app. A malformed join link is kept as "" so the prompt says the link doesn't work. */
    fun offer(link: String) = set(JoinLinks.tokenFrom(link) ?: "")

    fun clear() = set(null)

    private fun set(token: String?) {
        _token.value = token
        prefs.put(KEY, token)
    }

    private companion object {
        const val KEY = "pending_join_token"
    }
}

private sealed interface JoinState {
    data object Loading : JoinState
    data class Ready(val preview: JoinPreview, val joining: Boolean = false, val error: String? = null) : JoinState
    data object Invalid : JoinState
    data class Failed(val message: String) : JoinState
}

/**
 * "Join <group>?" for the link [token]. Already a member: opens the group at once. Every way out
 * (joined, not now, invalid link) ends in [onDone], which clears the pending link.
 */
@Composable
fun JoinGroupPrompt(
    token: String,
    preview: suspend (token: String) -> Result<JoinPreview>,
    join: suspend (token: String) -> Result<String>,
    onOpenGroup: (groupId: String) -> Unit,
    showMessage: (String) -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var state by remember(token) { mutableStateOf<JoinState>(JoinState.Loading) }
    var attempt by remember(token) { mutableIntStateOf(0) }
    LaunchedEffect(token, attempt) {
        state = JoinState.Loading
        preview(token).fold(
            onSuccess = {
                if (it.alreadyMember) {
                    onOpenGroup(it.groupId)
                    onDone()
                } else {
                    state = JoinState.Ready(it)
                }
            },
            onFailure = {
                state = if (it is InvalidJoinLinkException) JoinState.Invalid
                else JoinState.Failed(it.message ?: getString(Res.string.error_unknown))
            },
        )
    }
    val notNow = @Composable { enabled: Boolean ->
        TextButton(onClick = onDone, enabled = enabled) { Text(stringResource(Res.string.join_prompt_not_now)) }
    }

    when (val current = state) {
        JoinState.Loading -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(Res.string.join_prompt_loading)) },
            text = { CircularProgressIndicator() },
            confirmButton = { notNow(true) },
        )
        is JoinState.Ready -> AlertDialog(
            onDismissRequest = { if (!current.joining) onDone() },
            title = { Text(stringResource(Res.string.join_prompt_title, current.preview.groupName)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.join_prompt_body))
                    current.error?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !current.joining,
                    onClick = {
                        scope.launch {
                            state = current.copy(joining = true, error = null)
                            join(token).fold(
                                onSuccess = { groupId ->
                                    val joined = getString(Res.string.join_joined, current.preview.groupName)
                                    onOpenGroup(groupId)
                                    showMessage(joined)
                                    onDone()
                                },
                                onFailure = { state = current.copy(error = it.message ?: getString(Res.string.error_unknown)) },
                            )
                        }
                    },
                ) { Text(stringResource(Res.string.join_prompt_join)) }
            },
            dismissButton = { notNow(!current.joining) },
        )
        JoinState.Invalid -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(Res.string.join_invalid_title)) },
            text = {
                Text(stringResource(Res.string.join_invalid_body), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            },
            confirmButton = { TextButton(onClick = onDone) { Text(stringResource(Res.string.action_ok)) } },
        )
        is JoinState.Failed -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(Res.string.join_failed_title)) },
            text = { Text(current.message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
            confirmButton = { TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.common_state_retry)) } },
            dismissButton = { notNow(true) },
        )
    }
}
