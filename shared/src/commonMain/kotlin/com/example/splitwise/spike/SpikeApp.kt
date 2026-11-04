package com.example.splitwise.spike

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.example.splitwise.shared.resources.Res
import com.example.splitwise.shared.resources.contacts_hidden_no_email
import com.example.splitwise.shared.resources.invite_send_friend
import com.example.splitwise.shared.resources.invite_send_friend_text
import com.example.splitwise.shared.resources.invite_send_group_many
import com.example.splitwise.shared.resources.contacts_no_matches
import com.example.splitwise.shared.resources.spike_amp
import com.example.splitwise.shared.resources.spike_percent
import com.example.splitwise.shared.resources.spike_quote
import com.example.splitwise.shared.resources.spike_unicode
import com.example.splitwise.shared.resources.spike_unicode_escape
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// Phase 0 spike (docs/IOS_PORT.md). Delete this package once Phase 4 moves the real UI here.

@Serializable data object SpikeHome : NavKey

@Serializable data class SpikeDetail(val id: String) : NavKey

/** Non-Android targets have no reflection: every NavKey subtype is registered here, as Phase 4 must do for NavigationKeys.kt. */
private val navConfig = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(SpikeHome::class)
            subclass(SpikeDetail::class)
        }
    }
}

@Composable
fun SpikeApp() {
    MaterialTheme {
        val log = remember { mutableStateListOf<String>() }
        LaunchedEffect(Unit) { runFirebaseSpike { line -> println("SPIKE $line"); log += line } }
        val backStack = rememberNavBackStack(navConfig, SpikeHome)
        NavDisplay(
            backStack = backStack,
            onBack = { backStack.removeLastOrNull() },
            entryProvider = entryProvider {
                entry<SpikeHome> { Home(log) { backStack.add(SpikeDetail(it)) } }
                entry<SpikeDetail> { Detail(it.id) { backStack.removeLastOrNull() } }
            },
        )
    }
}

@Composable
private fun Home(log: List<String>, open: (String) -> Unit) {
    val haze = rememberHazeState()
    Box(Modifier.fillMaxSize().background(Color.White)) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(haze),
            contentPadding = PaddingValues(top = 120.dp, start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Button(onClick = { open("expense-42") }) { Text("Push SpikeDetail") } }
            item { Strings() }
            items(12) { i ->
                Box(
                    Modifier.fillMaxWidth().height(56.dp)
                        .background(listOf(Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFFDD835))[i % 4]),
                    contentAlignment = Alignment.CenterStart,
                ) { Text("  Row $i", color = Color.White) }
            }
            items(log) { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        // Glass bar: the rows scroll under it blurred, like GlassChrome's haze path.
        Row(
            Modifier.fillMaxWidth()
                .hazeEffect(haze, HazeStyle(backgroundColor = Color.White, tint = HazeTint(Color.White.copy(alpha = 0.3f)), blurRadius = 20.dp))
                .statusBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("OweOrbit spike", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            listOf(Icons.Filled.Handshake, Icons.Filled.Payments, Icons.Filled.Savings, Icons.AutoMirrored.Filled.ReceiptLong).forEach {
                Icon(it, contentDescription = null, Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun Strings() = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(stringResource(Res.string.invite_send_friend, "sara@example.com"))
    Text(stringResource(Res.string.invite_send_friend_text, "OweOrbit", "ali@example.com", "https://oweorbit.app"))
    Text(stringResource(Res.string.contacts_no_matches, "zar"))
    Text(pluralStringResource(Res.plurals.invite_send_group_many, 1, 1, "Trip"))
    Text(pluralStringResource(Res.plurals.invite_send_group_many, 3, 3, "Trip"))
    Text(pluralStringResource(Res.plurals.contacts_hidden_no_email, 2, 2))
    Text(stringResource(Res.string.spike_quote, "rent"))
    Text(stringResource(Res.string.spike_percent, "$5.00"))
    Text(stringResource(Res.string.spike_amp))
    Text(stringResource(Res.string.spike_unicode))
    Text(stringResource(Res.string.spike_unicode_escape))
}

@Composable
private fun Detail(id: String, back: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFFF1F1F1)).statusBarsPadding().padding(16.dp)) {
        IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text("SpikeDetail(id=$id)", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.clickable(onClick = back))
        Text("Swipe from the left edge or tap back to pop.")
    }
}
