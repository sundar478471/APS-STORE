package com.abiramipaperstores.inventory.notifications

import android.content.Context
import android.util.Log
import com.abiramipaperstores.inventory.models.PaperItem
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

enum class AlertType {
    LOW_STOCK,
    OUT_OF_STOCK
}

object InventoryAlertManager {

    suspend fun evaluateAndDispatchAlert(
        context: Context,
        firestore: FirebaseFirestore,
        item: PaperItem
    ) {
        try {
            val totalStock = item.totalStock
            val threshold = item.minimumStock

            val alertType = when {
                totalStock <= 0 -> AlertType.OUT_OF_STOCK
                totalStock <= threshold -> AlertType.LOW_STOCK
                else -> return
            }

            val tz = TimeZone.getTimeZone("Asia/Kolkata")
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).apply { timeZone = tz }
            val calendarDate = sdf.format(Date())

            val deduplicationKey = "${item.id}_${alertType.name}_$calendarDate"
            val logRef = firestore.collection("notification_logs").document(deduplicationKey)

            val dispatched = firestore.runTransaction { transaction ->
                val snapshot = transaction.get(logRef)
                if (snapshot.exists()) {
                    false
                } else {
                    val logData = mapOf(
                        "itemId" to item.id,
                        "itemName" to item.name,
                        "alertType" to alertType.name,
                        "calendarDate" to calendarDate,
                        "timestamp" to FieldValue.serverTimestamp()
                    )
                    transaction.set(logRef, logData)
                    true
                }
            }.await()

            if (dispatched) {
                val (title, body) = when (alertType) {
                    AlertType.OUT_OF_STOCK -> {
                        "🚨 Out of Stock Alert" to "${item.name} is out of stock. Current stock: 0 ${item.unitSymbol}. Sale/issue is unavailable until stock is added."
                    }
                    AlertType.LOW_STOCK -> {
                        "🔴 Low Stock Alert" to "${item.name} is low in stock. Current stock: $totalStock ${item.unitSymbol}. Minimum stock level: $threshold ${item.unitSymbol}."
                    }
                }

                NotificationManagerHelper.showLocalAlertNotification(
                    context = context,
                    title = title,
                    message = body,
                    itemId = item.id
                )
                Log.d("InventoryAlertManager", "Dispatched $alertType notification for ${item.name} ($deduplicationKey)")
            }
        } catch (ex: Exception) {
            Log.e("InventoryAlertManager", "Error evaluating inventory alert: ${ex.localizedMessage}", ex)
        }
    }
}
