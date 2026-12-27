package com.abiramipaperstores.inventory.backup

import android.content.Context
import android.util.Log
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class SyncStatus {
    object Idle : SyncStatus()
    object Syncing : SyncStatus()
    data class Success(val message: String) : SyncStatus()
    data class Error(val message: String) : SyncStatus()
}

object SyncEngine {

    private const val TAG = "SyncEngine"
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _syncStatus = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    fun triggerAutoSync(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()) {
        val context = try { FirebaseApp.getInstance().applicationContext } catch (_: Exception) { return }
        scope.launch {
            processOutboxAndSync(context, firestore)
        }
    }

    fun triggerManualSync(firestore: FirebaseFirestore = FirebaseFirestore.getInstance(), onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        val context = try { FirebaseApp.getInstance().applicationContext } catch (_: Exception) {
            onComplete(false, "App context not initialized")
            return
        }
        scope.launch {
            _syncStatus.value = SyncStatus.Syncing
            val success = processOutboxAndSync(context, firestore)
            if (success) {
                _syncStatus.value = SyncStatus.Success("Sync & Reconciliation Completed Successfully")
                onComplete(true, "Sync & Reconciliation Completed Successfully")
            } else {
                _syncStatus.value = SyncStatus.Error("Sync completed with pending/failed items")
                onComplete(false, "Sync completed with pending/failed items")
                enqueueWorkManagerSync()
            }
        }
    }

    suspend fun processOutboxAndSync(context: Context, firestore: FirebaseFirestore): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "SYNC_ENGINE_START: Pushing live backup & sync POST to Cloudflare D1...")
            val result = CloudflareD1SyncHelper.syncNow(firestore)
            if (result.success) {
                Log.d(TAG, "SYNC_ENGINE_SUCCESS: D1 backup & sync completed successfully.")
                _syncStatus.value = SyncStatus.Success("Sync Completed Successfully")
                return@withContext true
            } else {
                Log.w(TAG, "SYNC_ENGINE_FAIL: D1 sync failed: ${result.message}")
                _syncStatus.value = SyncStatus.Error("Sync failed: ${result.message}")
                enqueueWorkManagerSync()
                return@withContext false
            }
        } catch (e: Exception) {
            Log.e(TAG, "SYNC_ENGINE_EXCEPTION: ${e.message}", e)
            _syncStatus.value = SyncStatus.Error(e.localizedMessage ?: "Sync error")
            enqueueWorkManagerSync()
            return@withContext false
        }
    }

    private fun enqueueWorkManagerSync() {
        try {
            val context = FirebaseApp.getInstance().applicationContext
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val workRequest = OneTimeWorkRequestBuilder<CloudflareD1SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "CloudflareD1SyncUnique",
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
            Log.d(TAG, "WorkManager background sync successfully enqueued.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enqueue WorkManager sync: ${e.message}", e)
        }
    }
}
