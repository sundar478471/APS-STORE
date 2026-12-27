package com.abiramipaperstores.inventory.notifications

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class InventoryFCMService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("InventoryFCMService", "FCM Registration Token refreshed: $token")
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val data = remoteMessage.data
        val title = remoteMessage.notification?.title ?: data["title"] ?: "Inventory Alert"
        val message = remoteMessage.notification?.body ?: data["message"] ?: "Stock level update."
        val itemId = data["itemId"]?.toLongOrNull() ?: 0L

        NotificationManagerHelper.showLocalAlertNotification(
            context = applicationContext,
            title = title,
            message = message,
            itemId = itemId
        )
    }
}
