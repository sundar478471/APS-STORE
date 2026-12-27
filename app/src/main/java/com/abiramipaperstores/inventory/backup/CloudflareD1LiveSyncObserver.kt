package com.abiramipaperstores.inventory.backup

import android.util.Log
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/**
 * CloudflareD1LiveSyncObserver:
 * Continuously monitors all Firestore collections in real-time.
 * Ensures that EVERY data update on Firestore (whether generated locally in the app, 
 * via Firebase Console, or by external clients) is 100% automatically synchronized 
 * to the Cloudflare D1 database table at:
 * https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/backup
 */
object CloudflareD1LiveSyncObserver {
    private const val TAG = "D1LiveSyncObserver"
    private val isObserving = AtomicBoolean(false)
    private val registrations = mutableListOf<ListenerRegistration>()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var syncJob: Job? = null

    fun startObserving(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()) {
        if (isObserving.getAndSet(true)) return
        Log.d(TAG, "Starting 100% automatic Firestore to D1 live sync observer...")

        val collectionsToWatch = listOf(
            FirestoreCollections.ITEMS,
            FirestoreCollections.TRANSACTIONS,
            FirestoreCollections.CATEGORIES,
            FirestoreCollections.BRANDS,
            FirestoreCollections.UNITS,
            FirestoreCollections.USERS
        )

        for (colName in collectionsToWatch) {
            val reg = firestore.collection(colName)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Snapshot listener error on $colName: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        triggerDebouncedSync(firestore)
                    }
                }
            registrations.add(reg)
        }
    }

    private fun triggerDebouncedSync(firestore: FirebaseFirestore) {
        syncJob?.cancel()
        syncJob = scope.launch {
            delay(2000L) // 2-second debounce to batch rapid changes safely
            try {
                Log.d(TAG, "Triggering automatic live Cloudflare D1 backup sync to https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/backup...")
                CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore)
            } catch (ex: Exception) {
                Log.e(TAG, "Automatic D1 sync failed: ${ex.localizedMessage}", ex)
            }
        }
    }

    fun stopObserving() {
        isObserving.set(false)
        syncJob?.cancel()
        registrations.forEach { it.remove() }
        registrations.clear()
        Log.d(TAG, "Stopped D1 live sync observer.")
    }
}
