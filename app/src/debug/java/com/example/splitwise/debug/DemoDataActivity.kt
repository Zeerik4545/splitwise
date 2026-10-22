package com.example.splitwise.debug

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.splitwise.MainActivity
import com.example.splitwise.SplitwiseApp
import com.example.splitwise.data.SessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Debug builds only. Sign in to the app first, then:
 * `adb shell am start -n com.example.splitwise/.debug.DemoDataActivity`
 * (also a "Demo data" launcher icon). Seeds on open; the summary is shown and logged under tag DemoData, then
 * "Open the app" goes to it.
 */
class DemoDataActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as SplitwiseApp).container.splitwiseRepository
        setContent {
            var text by remember { mutableStateOf("Seeding demo data...") }
            var done by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                val session = withTimeoutOrNull(10_000) { repo.sessionState.first { it is SessionState.SignedIn } } as? SessionState.SignedIn
                text = if (session == null) "Not signed in. Sign in to the app, then open this screen again."
                else runCatching { DemoSeeder.seed(repo, session.member.id) { Log.i("DemoData", it) } }
                    .getOrElse { "Seeding failed: ${it.message}" }
                Log.i("DemoData", text)
                done = true
            }
            // A Surface, so the text has a background and colour to sit on (the window behind it is dark).
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                    if (done) {
                        Button(onClick = { startActivity(Intent(this@DemoDataActivity, MainActivity::class.java)); finish() }) {
                            Text("Open the app")
                        }
                    }
                }
            }
        }
    }
}
