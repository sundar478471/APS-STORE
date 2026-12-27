package com.abiramipaperstores.inventory.backup

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class SyncOutboxItem(
    val id: String = UUID.randomUUID().toString(),
    val collection: String,
    val documentId: String,
    val operation: String = "UPSERT", // UPSERT or DELETE
    val clientRequestId: String = UUID.randomUUID().toString(),
    val payloadJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val status: String = "PENDING", // PENDING, SYNCING, SYNCED, RETRY_PENDING, FAILED
    val attemptCount: Int = 0,
    val nextRetryAt: Long = 0L,
    val lastErrorCode: String? = null,
    val lastErrorMessage: String? = null
)

object SyncOutboxStore {

    private const val PREF_NAME = "aps_sync_outbox_prefs"
    private const val KEY_OUTBOX = "outbox_items_json"
    private val gson = Gson()

    private fun getPrefs(context: Context) =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun enqueue(context: Context, item: SyncOutboxItem) {
        val items = getAllItems(context).toMutableList()
        // Replace existing pending item for same collection + documentId to avoid duplicates & ensure latest state
        items.removeAll { it.collection == item.collection && it.documentId == item.documentId && it.status != "SYNCED" }
        items.add(item)
        saveAll(context, items)
    }

    @Synchronized
    fun getAllItems(context: Context): List<SyncOutboxItem> {
        val json = getPrefs(context).getString(KEY_OUTBOX, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<SyncOutboxItem>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun getPendingItems(context: Context): List<SyncOutboxItem> {
        val now = System.currentTimeMillis()
        return getAllItems(context).filter {
            it.status == "PENDING" || it.status == "RETRY_PENDING" || (it.status == "SYNCING" && now - it.updatedAt > 60000L)
        }.filter {
            it.nextRetryAt <= now
        }
    }

    @Synchronized
    fun updateStatus(
        context: Context,
        id: String,
        status: String,
        attemptCount: Int,
        nextRetryAt: Long,
        errorCode: String?,
        errorMessage: String?
    ) {
        val items = getAllItems(context).toMutableList()
        val index = items.indexOfFirst { it.id == id }
        if (index != -1) {
            val old = items[index]
            items[index] = old.copy(
                status = status,
                attemptCount = attemptCount,
                nextRetryAt = nextRetryAt,
                lastErrorCode = errorCode,
                lastErrorMessage = errorMessage
            )
            saveAll(context, items)
        }
    }

    @Synchronized
    fun markSynced(context: Context, id: String) {
        val items = getAllItems(context).toMutableList()
        items.removeAll { it.id == id }
        saveAll(context, items)
    }

    @Synchronized
    private fun saveAll(context: Context, items: List<SyncOutboxItem>) {
        val json = gson.toJson(items)
        getPrefs(context).edit().putString(KEY_OUTBOX, json).apply()
    }
}
