package com.appletv.clone.data

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives Firebase Cloud Messaging (FCM) push notifications even when the app
 * is completely closed or killed, and displays them in the system notification bar.
 */
class VuroMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Token is fetched fresh at registration time via FirebaseMessaging.getInstance().token
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val status = message.data["status"].orEmpty()
        val title = message.notification?.title
            ?: message.data["title"]
            ?: when (status) {
                "approved" -> "Registration Approved"
                "rejected" -> "Registration Declined"
                else -> "Vuro"
            }
        val body = message.notification?.body
            ?: message.data["body"]
            ?: return

        if (status == "approved" || status == "rejected") {
            ApiConfig(applicationContext).pendingStatus = status
            ApprovalCheckJobService.cancel(applicationContext)
        }
        ApprovalCheckJobService.showNotification(applicationContext, title = title, body = body)
    }
}
