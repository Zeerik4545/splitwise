package com.example.splitwise.notifications

import com.example.splitwise.SplitwiseApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** FCM's entry point: new tokens and the relay's data-only pushes go to the app's [Push] (null in benchmark builds). */
class PushService : FirebaseMessagingService() {
    private val push get() = (application as SplitwiseApp).container.push

    override fun onNewToken(token: String) {
        push?.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        push?.show(message.data)
    }
}
