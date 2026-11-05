package com.example.splitwise.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.PendingIntent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.splitwise.MainActivity
import com.example.splitwise.R
import com.example.splitwise.data.sync.QueuedWrite
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Push notifications on the device (docs/NOTIFICATIONS.md). Keeps this install's FCM token in
 * `users/{uid}/devices/{installation id}` while someone is signed in, tells the relay at [relayUrl] what the user just
 * did, and shows what the relay sends. [relayUrl] "" sends nothing (release builds until the Worker is deployed).
 * Never logs ids, tokens or text: invitation ids hold emails.
 */
class Push(
    private val context: Context,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val relayUrl: String,
) : PushNotifier {
    private val messaging get() = FirebaseMessaging.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** This install's id, kept by [register] so sign-out can delete the doc at once. */
    @Volatile private var deviceId: String? = null

    init {
        // Up front, so the system settings list every kind before the first push arrives.
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(
            PushChannel.entries.map {
                NotificationChannelCompat.Builder(it.id, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(context.getString(it.label))
                    .setDescription(context.getString(it.description))
                    .build()
            },
        )
    }

    private fun device(uid: String, id: String) =
        firestore.collection("users").document(uid).collection("devices").document(id)

    override fun register(uid: String) = register(uid, null)

    /** A session started (sign-in, app start) or FCM rotated the [token]: this device's doc holds the current one. */
    private fun register(uid: String, token: String?) {
        scope.launch {
            runCatching {
                val id = FirebaseInstallations.getInstance().id.await().also { deviceId = it }
                val current = token ?: messaging.token.await()
                device(uid, id).set(mapOf("token" to current, "platform" to "android", "updatedAt" to FieldValue.serverTimestamp())).await()
            }.onFailure { Log.w(TAG, "Couldn't register for push: ${it.javaClass.simpleName}") }
        }
    }

    /** FirebaseMessagingService.onNewToken: only a signed-in user has a doc to update. */
    fun onNewToken(token: String) {
        auth.currentUser?.uid?.let { register(it, token) }
    }

    /**
     * Runs before sign-out, while the rules still let [uid] delete this device's doc. A write queued for a signed-out
     * user only goes out at their next sign-in, so when [online] this waits (briefly) for the server. The FCM token is
     * deleted too, so a doc that survives offline points at a dead token the relay prunes; what's on screen is cleared.
     */
    override suspend fun unregister(uid: String, online: Boolean) {
        NotificationManagerCompat.from(context).cancelAll()
        deviceId?.let { id ->
            val delete = device(uid, id).delete()
            if (online) withTimeoutOrNull(SIGN_OUT_WAIT_MS) { runCatching { delete.await() } }
        }
        messaging.deleteToken() // runs on its own; needs no signed-in user
    }

    override fun confirmed(write: QueuedWrite) = notify(RelayEvent.confirmed(write))
    override fun expenseChanged(expenseId: String) = notify(RelayEvent.expenseChanged(expenseId))
    override fun memberAdded(groupId: String, memberId: String) = notify(RelayEvent.memberAdded(groupId, memberId))

    /**
     * Tells the relay what the signed-in user just did (after the server confirmed it); the relay works out who
     * to tell and what to say. Fire and forget.
     * ponytail: one attempt, no retry queue; a lost call means no push, and the change still shows in the app.
     */
    fun notify(event: RelayEvent) {
        if (relayUrl.isEmpty()) return
        val user = auth.currentUser ?: return
        scope.launch {
            runCatching {
                val idToken = user.getIdToken(false).await().token ?: return@runCatching
                val body = JSONObject(event.ids).put("type", event.type).toString().toByteArray()
                val conn = URL("$relayUrl/notify").openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = TIMEOUT_MS
                    conn.readTimeout = TIMEOUT_MS
                    conn.doOutput = true
                    conn.setFixedLengthStreamingMode(body.size)
                    conn.setRequestProperty("Authorization", "Bearer $idToken")
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body) }
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) Log.w(TAG, "Relay answered ${conn.responseCode} to ${event.type}")
                } finally {
                    conn.disconnect()
                }
            }.onFailure { Log.w(TAG, "Relay unreachable for ${event.type}: ${it.javaClass.simpleName}") }
        }
    }

    /** FirebaseMessagingService.onMessageReceived: a push for the signed-in user becomes a notification. */
    fun show(data: Map<String, String>) {
        val message = PushMessage.parse(data, auth.currentUser?.uid) ?: return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        val open = Intent(context, MainActivity::class.java)
            .putExtra(DeepLinks.EXTRA, message.link)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // One request code per item, so each notification keeps its own link.
        val tap = PendingIntent.getActivity(context, message.tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val appName = context.getString(R.string.app_name)
        val lockScreen = builder(message).setContentTitle(appName).setContentText(message.publicBody).build()
        manager.notify(
            message.tag, NOTIFICATION_ID,
            builder(message)
                .setContentTitle(message.title)
                .setContentText(message.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message.body))
                .setPublicVersion(lockScreen)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true) // a repeat of the same item updates quietly
                .build(),
        )
        // The group's summary: Android stacks its notifications under it; only the new one alerts.
        manager.notify(
            "summary:${message.bundle}", NOTIFICATION_ID,
            builder(message)
                .setContentTitle(message.bundleTitle ?: appName)
                .setPublicVersion(lockScreen)
                .setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun builder(message: PushMessage) = NotificationCompat.Builder(context, message.channel.id)
        .setSmallIcon(R.drawable.brand_mark)
        .setCategory(NotificationCompat.CATEGORY_SOCIAL)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .setGroup(message.bundle)

    private companion object {
        const val TAG = "Push"
        const val NOTIFICATION_ID = 1
        const val TIMEOUT_MS = 10_000
        const val SIGN_OUT_WAIT_MS = 2_000L
    }
}
