package com.abiramipaperstores.inventory.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore

class CloudflareD1SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val report = CloudflareD1SyncHelper.reconcileFirestoreWithD1(FirebaseFirestore.getInstance())
            if (report.overallStatus == "CONSISTENT" || report.failedRepairs == 0) {
                Result.success()
            } else {
                Result.retry()
            }
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
