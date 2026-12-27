package com.abiramipaperstores.inventory.backup

import android.util.Log
import androidx.work.*
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.abiramipaperstores.inventory.models.*
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

data class D1SyncResult(
    val success: Boolean,
    val statusCode: Int = 0,
    val errorType: String? = null,
    val message: String,
    val responseBody: String? = null,
    val requestId: String? = null,
    val exceptionClass: String? = null,
    val elapsedTimeMs: Long = 0L,
    val endpointHostname: String = "abirami-paper-stores-api.alagappan3580.workers.dev"
)

data class CollectionReconciliationStats(
    val collection: String,
    val firestoreCount: Int,
    val d1Count: Int,
    val missingIds: List<String>,
    val extraIds: List<String>,
    val fieldMismatches: Int,
    val status: String
)

data class ReconciliationReport(
    val collectionReports: Map<String, CollectionReconciliationStats>,
    val totalFirestoreDocuments: Int,
    val totalD1Rows: Int,
    val totalMissing: Int,
    val totalExtra: Int,
    val totalMismatches: Int,
    val failedRepairs: Int,
    val pendingRepairs: Int,
    val overallStatus: String
)

object CloudflareD1SyncHelper {

    private const val TAG = "CloudflareD1SyncHelper"
    private const val WORKER_BACKUP_URL = "https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/backup"
    private val gson = Gson()

    private const val MAX_RETRIES = 3
    private const val INITIAL_DELAY_MS = 2000L

    /**
     * Triggered automatically in the background whenever any item, transaction, category, brand,
     * unit, or user record is changed in Firestore.
     * Synchronizes the full dataset to Cloudflare D1 automatically with retry logic and WorkManager persistence.
     */
    fun triggerAutoSyncToD1(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()) {
        SyncEngine.triggerAutoSync(firestore)
    }

    /**
     * Synchronizes the full dataset (including deletions) to Cloudflare D1 synchronously with retry logic.
     * Guaranteed to run off the Main thread using Dispatchers.IO.
     */
    suspend fun syncNow(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()): D1SyncResult = withContext(Dispatchers.IO) {
        val currentThreadName = Thread.currentThread().name
        Log.d(TAG, "D1_SYNC_START: Thread=$currentThreadName (ID: ${Thread.currentThread().id})")

        var attempt = 0
        var lastResult: D1SyncResult? = null
        val requestId = UUID.randomUUID().toString()
        val startTime = System.currentTimeMillis()

        while (attempt < MAX_RETRIES) {
            try {
                val jsonPayload = fetchDatasetAsJson(firestore)
                
                Log.d(TAG, "D1_SYNC_HTTP_REQUEST: requestId=$requestId, thread=$currentThreadName, payloadSize=${jsonPayload.length}")

                val url = URL(WORKER_BACKUP_URL)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("X-Request-ID", requestId)
                conn.doOutput = true
                conn.connectTimeout = 30000
                conn.readTimeout = 30000

                conn.outputStream.use { os ->
                    os.write(jsonPayload.toByteArray(Charsets.UTF_8))
                }

                val responseCode = conn.responseCode
                val elapsedTime = System.currentTimeMillis() - startTime
                Log.d(TAG, "D1_SYNC_HTTP_RESPONSE: requestId=$requestId, status=$responseCode, elapsed=${elapsedTime}ms")

                if (responseCode in 200..299) {
                    val respBody = try {
                        conn.inputStream.bufferedReader().use { it.readText() }
                    } catch (_: Exception) { null }
                    return@withContext D1SyncResult(
                        success = true,
                        statusCode = responseCode,
                        message = "D1 Sync Successful",
                        responseBody = respBody,
                        requestId = requestId,
                        elapsedTimeMs = elapsedTime
                    )
                } else {
                    val errBody = try {
                        conn.errorStream?.bufferedReader()?.use { it.readText() }
                            ?: conn.inputStream.bufferedReader().use { it.readText() }
                    } catch (_: Exception) { "No error body" }

                    val res = D1SyncResult(
                        success = false,
                        statusCode = responseCode,
                        errorType = if (responseCode >= 500) "SERVER_ERROR" else "CLIENT_ERROR",
                        message = "HTTP $responseCode: $errBody",
                        responseBody = errBody,
                        requestId = requestId,
                        elapsedTimeMs = elapsedTime
                    )
                    lastResult = res
                    throw ProtocolException("HTTP $responseCode")
                }
            } catch (e: SocketTimeoutException) {
                val elapsedTime = System.currentTimeMillis() - startTime
                Log.e(TAG, "D1_SYNC_TIMEOUT: requestId=$requestId, error=${e.message}", e)
                val res = D1SyncResult(
                    success = false,
                    statusCode = 0,
                    errorType = "TIMEOUT_ERROR",
                    message = "Connection timeout while syncing to Cloudflare D1: ${e.localizedMessage ?: "Request timed out"}",
                    requestId = requestId,
                    exceptionClass = e.javaClass.simpleName,
                    elapsedTimeMs = elapsedTime
                )
                lastResult = res
                attempt++
                if (attempt < MAX_RETRIES) {
                    delay(INITIAL_DELAY_MS * attempt)
                }
            } catch (e: IOException) {
                val elapsedTime = System.currentTimeMillis() - startTime
                Log.e(TAG, "D1_SYNC_IO_ERROR: requestId=$requestId, error=${e.message}", e)
                val res = D1SyncResult(
                    success = false,
                    statusCode = 0,
                    errorType = "NETWORK_ERROR",
                    message = "Network connection failed (Check internet/SSL): ${e.localizedMessage ?: "IO Exception"}",
                    requestId = requestId,
                    exceptionClass = e.javaClass.simpleName,
                    elapsedTimeMs = elapsedTime
                )
                lastResult = res
                attempt++
                if (attempt < MAX_RETRIES) {
                    delay(INITIAL_DELAY_MS * attempt)
                }
            } catch (e: Exception) {
                val elapsedTime = System.currentTimeMillis() - startTime
                Log.e(TAG, "D1_SYNC_EXCEPTION: requestId=$requestId, error=${e.message}", e)
                val res = D1SyncResult(
                    success = false,
                    statusCode = 0,
                    errorType = "EXCEPTION_ERROR",
                    message = "Exception [${e.javaClass.simpleName}]: ${e.localizedMessage ?: e.message ?: "Unexpected error during synchronization"}",
                    requestId = requestId,
                    exceptionClass = e.javaClass.simpleName,
                    elapsedTimeMs = elapsedTime
                )
                lastResult = res
                attempt++
                if (attempt < MAX_RETRIES) {
                    delay(INITIAL_DELAY_MS * attempt)
                }
            }
        }

        val finalElapsed = System.currentTimeMillis() - startTime
        return@withContext lastResult ?: D1SyncResult(
            success = false,
            statusCode = 0,
            errorType = "MAX_RETRIES_EXCEEDED",
            message = "D1 Sync Failed after $MAX_RETRIES attempts",
            requestId = requestId,
            elapsedTimeMs = finalElapsed
        )
    }

    private suspend fun fetchDatasetAsJson(firestore: FirebaseFirestore): String {
        // Read items
        val itemsSnap = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val itemsList = itemsSnap.documents.mapNotNull { doc ->
            try {
                val numId = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L)
                PaperItem(
                    id = numId,
                    code = doc.getString("code").orEmpty(),
                    name = doc.getString("name").orEmpty(),
                    categoryId = doc.getLong("categoryId") ?: 0L,
                    categoryName = doc.getString("categoryName").orEmpty(),
                    brandId = doc.getLong("brandId"),
                    brandName = doc.getString("brandName").orEmpty(),
                    unitId = doc.getLong("unitId") ?: 0L,
                    unitSymbol = doc.getString("unitSymbol").orEmpty(),
                    gsm = doc.getLong("gsm")?.toInt() ?: 0,
                    size = doc.getString("size").orEmpty(),
                    shopStock = doc.getLong("shopStock")?.toInt() ?: 0,
                    godownStock = doc.getLong("godownStock")?.toInt() ?: 0,
                    minimumStock = doc.getLong("minimumStock")?.toInt() ?: 10,
                    isActive = doc.getBoolean("isActive") ?: true,
                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                )
            } catch (_: Exception) {
                null
            }
        }

        // Read categories
        val catSnap = firestore.collection(FirestoreCollections.CATEGORIES).get().await()
        val categoriesList = catSnap.documents.mapNotNull { doc ->
            try {
                Category(
                    id = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L),
                    name = doc.getString("name").orEmpty(),
                    description = doc.getString("description").orEmpty(),
                    isActive = doc.getBoolean("isActive") ?: true,
                )
            } catch (_: Exception) {
                null
            }
        }

        // Read brands
        val brandSnap = firestore.collection(FirestoreCollections.BRANDS).get().await()
        val brandsList = brandSnap.documents.mapNotNull { doc ->
            try {
                Brand(
                    id = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L),
                    name = doc.getString("name").orEmpty(),
                    isActive = doc.getBoolean("isActive") ?: true,
                )
            } catch (_: Exception) {
                null
            }
        }

        // Read units
        val unitSnap = firestore.collection(FirestoreCollections.UNITS).get().await()
        val unitsList = unitSnap.documents.mapNotNull { doc ->
            try {
                PaperUnit(
                    id = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L),
                    name = doc.getString("name").orEmpty(),
                    symbol = doc.getString("symbol").orEmpty(),
                    isActive = doc.getBoolean("isActive") ?: true,
                )
            } catch (_: Exception) {
                null
            }
        }

        // Read users
        val usersSnap = firestore.collection(FirestoreCollections.USERS).get().await()
        val usersList = usersSnap.documents.mapNotNull { doc ->
            try {
                val uid = doc.id
                val numId = (doc.getLong("id") ?: uid.hashCode().toLong()).coerceAtLeast(1L)
                val roleStr = doc.getString("role") ?: UserRole.STAFF.name
                val role = try {
                    UserRole.valueOf(roleStr.uppercase())
                } catch (_: Exception) {
                    UserRole.STAFF
                }
                User(
                    id = numId,
                    uid = uid,
                    username = doc.getString("username").orEmpty(),
                    mobileNumber = doc.getString("mobileNumber"),
                    email = doc.getString("email"),
                    fullName = doc.getString("fullName") ?: doc.getString("displayName").orEmpty(),
                    role = role,
                    isActive = doc.getBoolean("isActive") ?: true,
                )
            } catch (_: Exception) {
                null
            }
        }

        // Read transactions from single Firestore transactions collection and classify into 7 tables
        val txnSnap = firestore.collection(FirestoreCollections.TRANSACTIONS).get().await()
        val adjustmentsList = mutableListOf<Map<String, Any?>>()
        val inwardList = mutableListOf<Map<String, Any?>>()
        val outwardList = mutableListOf<Map<String, Any?>>()
        val returnList = mutableListOf<Map<String, Any?>>()
        val receiptList = mutableListOf<Map<String, Any?>>()
        val salesList = mutableListOf<Map<String, Any?>>()
        val transferList = mutableListOf<Map<String, Any?>>()

        for (doc in txnSnap.documents) {
            val data = doc.data ?: continue
            val code = (data["transactionCode"] as? String)?.uppercase() ?: ""
            val type = (data["transactionType"] as? String)?.uppercase() ?: ""

            val prefix = when {
                code.startsWith("AD") || type.contains("ADJUST") -> "AD"
                code.startsWith("IN") || type.contains("INWARD") || type.contains("STOCK_ENTRY") || type.contains("OPENING_STOCK") -> "IN"
                code.startsWith("OS") || type.contains("OUTWARD") -> "OS"
                code.startsWith("RT") || type.contains("RETURN") -> "RT"
                code.startsWith("RV") || type.contains("RECEIPT") || type.contains("REVERSAL") -> "RV"
                code.startsWith("SL") || type.contains("SALE") -> "SL"
                code.startsWith("TR") || type.contains("TRANSFER") -> "TR"
                else -> "SL"
            }

            when (prefix) {
                "AD" -> adjustmentsList.add(data)
                "IN" -> inwardList.add(data)
                "OS" -> outwardList.add(data)
                "RT" -> returnList.add(data)
                "RV" -> receiptList.add(data)
                "SL" -> salesList.add(data)
                "TR" -> transferList.add(data)
                else -> salesList.add(data)
            }
        }

        val payloadMap = mapOf(
            "categories" to categoriesList,
            "brands" to brandsList,
            "units" to unitsList,
            "items" to itemsList,
            "adjustments" to adjustmentsList,
            "inward_transactions" to inwardList,
            "outward_transactions" to outwardList,
            "return_transactions" to returnList,
            "receipt_transactions" to receiptList,
            "sales_transactions" to salesList,
            "transfer_transactions" to transferList,
            "users" to usersList,
            "transaction_counters" to firestore.collection("transaction_counters").get().await().documents.mapNotNull { doc ->
                try {
                    mapOf("prefix" to doc.id, "current_number" to (doc.getLong("currentNumber") ?: 0L))
                } catch (_: Exception) { null }
            },
            "notification_logs" to firestore.collection("notification_logs").get().await().documents.mapNotNull { doc ->
                try {
                    mapOf("id" to generateUniqueNumericId(doc.id), "deduplication_key" to doc.id, "timestamp" to (doc.getLong("timestamp") ?: System.currentTimeMillis()))
                } catch (_: Exception) { null }
            },
            "shared_items" to firestore.collection("shared_items").get().await().documents.mapNotNull { doc ->
                try {
                    mapOf("id" to (doc.getLong("id") ?: generateUniqueNumericId(doc.id)), "title" to doc.getString("title").orEmpty(), "description" to doc.getString("description").orEmpty(), "created_at" to (doc.getLong("createdAt") ?: doc.getLong("created_at") ?: System.currentTimeMillis()))
                } catch (_: Exception) { null }
            }
        )

        return gson.toJson(payloadMap)
    }

    suspend fun reconcileFirestoreWithD1(firestore: FirebaseFirestore = FirebaseFirestore.getInstance()): ReconciliationReport = withContext(Dispatchers.IO) {
        Log.d(TAG, "RECONCILIATION_START: Beginning Firestore vs Cloudflare D1 data reconciliation...")

        val d1State = fetchD1ReconciliationState()

        val firestoreCollections = mapOf(
            FirestoreCollections.ITEMS to firestore.collection(FirestoreCollections.ITEMS).get().await().documents,
            FirestoreCollections.CATEGORIES to firestore.collection(FirestoreCollections.CATEGORIES).get().await().documents,
            FirestoreCollections.BRANDS to firestore.collection(FirestoreCollections.BRANDS).get().await().documents,
            FirestoreCollections.UNITS to firestore.collection(FirestoreCollections.UNITS).get().await().documents,
            FirestoreCollections.USERS to firestore.collection(FirestoreCollections.USERS).get().await().documents,
            FirestoreCollections.ADJUSTMENTS to firestore.collection(FirestoreCollections.ADJUSTMENTS).get().await().documents,
            FirestoreCollections.INWARD_TRANSACTIONS to firestore.collection(FirestoreCollections.INWARD_TRANSACTIONS).get().await().documents,
            FirestoreCollections.OUTWARD_TRANSACTIONS to firestore.collection(FirestoreCollections.OUTWARD_TRANSACTIONS).get().await().documents,
            FirestoreCollections.RETURN_TRANSACTIONS to firestore.collection(FirestoreCollections.RETURN_TRANSACTIONS).get().await().documents,
            FirestoreCollections.RECEIPT_TRANSACTIONS to firestore.collection(FirestoreCollections.RECEIPT_TRANSACTIONS).get().await().documents,
            FirestoreCollections.SALES_TRANSACTIONS to firestore.collection(FirestoreCollections.SALES_TRANSACTIONS).get().await().documents,
            FirestoreCollections.TRANSFER_TRANSACTIONS to firestore.collection(FirestoreCollections.TRANSFER_TRANSACTIONS).get().await().documents
        )

        val collectionReports = mutableMapOf<String, CollectionReconciliationStats>()
        var totalFirestoreDocs = 0
        var totalD1Rows = 0
        var totalMissing = 0
        var totalExtra = 0
        var totalMismatches = 0

        val d1ItemsMap = (d1State?.get("items") as? List<Map<String, Any>>)?.associateBy { it["id"]?.toString() ?: it["code"]?.toString() ?: "" } ?: emptyMap()
        val d1CategoriesMap = (d1State?.get("categories") as? List<Map<String, Any>>)?.associateBy { it["id"]?.toString() ?: it["name"]?.toString() ?: "" } ?: emptyMap()
        val d1BrandsMap = (d1State?.get("brands") as? List<Map<String, Any>>)?.associateBy { it["id"]?.toString() ?: it["name"]?.toString() ?: "" } ?: emptyMap()
        val d1UnitsMap = (d1State?.get("units") as? List<Map<String, Any>>)?.associateBy { it["id"]?.toString() ?: it["symbol"]?.toString() ?: "" } ?: emptyMap()
        val d1UsersMap = (d1State?.get("users") as? List<Map<String, Any>>)?.associateBy { it["id"]?.toString() ?: it["uid"]?.toString() ?: "" } ?: emptyMap()

        for ((colName, docs) in firestoreCollections) {
            totalFirestoreDocs += docs.size
            val firestoreIds = docs.map { doc ->
                when (colName) {
                    FirestoreCollections.USERS -> doc.id
                    else -> doc.getLong("id")?.toString() ?: doc.id
                }
            }.toSet()

            val d1Map = when (colName) {
                FirestoreCollections.ITEMS -> d1ItemsMap
                FirestoreCollections.CATEGORIES -> d1CategoriesMap
                FirestoreCollections.BRANDS -> d1BrandsMap
                FirestoreCollections.UNITS -> d1UnitsMap
                FirestoreCollections.USERS -> d1UsersMap
                else -> emptyMap()
            }

            val d1Ids = d1Map.keys.toSet()
            totalD1Rows += d1Ids.size

            val missingIds = (firestoreIds - d1Ids).toList()
            val extraIds = (d1Ids - firestoreIds).toList()
            totalMissing += missingIds.size
            totalExtra += extraIds.size

            var mismatches = 0
            for (doc in docs) {
                val docId = when (colName) {
                    FirestoreCollections.USERS -> doc.id
                    else -> (doc.getLong("id")?.toString() ?: doc.id)
                }
                val d1Row = d1Map[docId]
                if (d1Row != null) {
                    val fsName = doc.getString("name") ?: doc.getString("username") ?: ""
                    val d1Name = d1Row["name"]?.toString() ?: d1Row["username"]?.toString() ?: ""
                    if (fsName.isNotEmpty() && d1Name.isNotEmpty() && fsName != d1Name) {
                        mismatches++
                    }
                }
            }
            totalMismatches += mismatches

            val status = if (missingIds.isEmpty() && mismatches == 0) "CONSISTENT" else "MISMATCHED"
            collectionReports[colName] = CollectionReconciliationStats(
                collection = colName,
                firestoreCount = docs.size,
                d1Count = d1Ids.size,
                missingIds = missingIds,
                extraIds = extraIds,
                fieldMismatches = mismatches,
                status = status
            )

            Log.d(TAG, "RECONCILIATION_COLLECTION [$colName]: FS=${docs.size}, D1=${d1Ids.size}, Missing=${missingIds.size}, Extra=${extraIds.size}, Mismatches=$mismatches")
        }

        var failedRepairs = 0
        var pendingRepairs = totalMissing + totalMismatches
        if (totalMissing > 0 || totalMismatches > 0) {
            Log.w(TAG, "RECONCILIATION_AUTO_REPAIR: Detected $totalMissing missing records and $totalMismatches mismatches. Triggering automatic sync repair...")
            val syncResult = syncNow(firestore)
            if (syncResult.success) {
                Log.d(TAG, "RECONCILIATION_AUTO_REPAIR_SUCCESS: Repair sync completed successfully.")
                pendingRepairs = 0
            } else {
                Log.e(TAG, "RECONCILIATION_AUTO_REPAIR_FAILED: Repair sync failed: ${syncResult.message}")
                failedRepairs = totalMissing + totalMismatches
            }
        }

        val overallStatus = if (totalMissing == 0 && totalMismatches == 0 && failedRepairs == 0) "CONSISTENT" else "REPAIRED_WITH_PENDING"

        val report = ReconciliationReport(
            collectionReports = collectionReports,
            totalFirestoreDocuments = totalFirestoreDocs,
            totalD1Rows = totalD1Rows,
            totalMissing = totalMissing,
            totalExtra = totalExtra,
            totalMismatches = totalMismatches,
            failedRepairs = failedRepairs,
            pendingRepairs = pendingRepairs,
            overallStatus = overallStatus
        )

        Log.d(TAG, "RECONCILIATION_COMPLETE: Status=$overallStatus, FS_Docs=$totalFirestoreDocs, D1_Rows=$totalD1Rows, Missing=$totalMissing, Mismatches=$totalMismatches")
        return@withContext report
    }

    private suspend fun fetchD1ReconciliationState(): Map<String, Any?>? {
        return try {
            val url = URL("https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/reconcile")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 10000
            val code = conn.responseCode
            if (code in 200..299) {
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                gson.fromJson(json, object : TypeToken<Map<String, Any?>>() {}.type)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch D1 reconciliation state: ${e.message}")
            null
        }
    }
}
