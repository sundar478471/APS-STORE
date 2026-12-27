package com.abiramipaperstores.inventory.repository

import android.content.Context
import android.util.Log
import com.abiramipaperstores.inventory.backup.CloudflareD1SyncHelper
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.notifications.InventoryAlertManager
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/*
 ==============================================================================
 TEST SCENARIO (Rule 34 Mandatory Test)
 ==============================================================================
 1. Opening Shop = 2, Opening Godown = 0
 2. Sale Shop = 1 -> Expected: shopStock = 1, godownStock = 0
 3. Edit Sale 1 -> 2 -> Expected: shopStock = 0, godownStock = 0
 4. Edit Sale 2 -> 1 -> Expected: shopStock = 1
 5. Delete/Reversal Sale -> Expected: shopStock = 2 (Opening remains 2)
 6. Transfer Shop -> Godown = 1 -> Expected: shopStock = 1, godownStock = 1
 7. Sale Shop = 1 -> Expected: shopStock = 0, godownStock = 1
 8. Transfer Godown -> Shop = 1 -> Expected: shopStock = 1, godownStock = 0
 ==============================================================================
*/

class StockRepository(
    private val context: Context? = null,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    // NOTE: Rule 24 & 25 - Automatic startup cleanup (cleanupOldRandomTransactions) has been REMOVED
    // to prevent destructive deletion of records or resetting of sequential transaction counters.

    fun getFinancialYear(timestamp: Long = System.currentTimeMillis()): String {
        val calendar = Calendar.getInstance(Locale.US).apply { timeInMillis = timestamp }
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // 1-based (Jan=1, Apr=4)
        val fyStartYear = if (month < 4) year - 1 else year
        val shortStart = fyStartYear % 100
        val shortEnd = (fyStartYear + 1) % 100
        return String.format(Locale.US, "%02d-%02d", shortStart, shortEnd)
    }

    private fun getTransactionPrefix(type: TransactionType): String {
        return when (type) {
            TransactionType.OPENING,
            TransactionType.OPENING_STOCK -> "OS"
            TransactionType.STOCK_ENTRY,
            TransactionType.PURCHASE -> "IN"
            TransactionType.GODOWN_TO_SHOP_TRANSFER,
            TransactionType.TRANSFER_OUT,
            TransactionType.TRANSFER_IN -> "TR"
            TransactionType.SALE -> "SL"
            TransactionType.RETURN,
            TransactionType.SALES_RETURN,
            TransactionType.PURCHASE_RETURN -> "RT"
            TransactionType.ADJUSTMENT_ADD,
            TransactionType.ADJUSTMENT_SUBTRACT,
            TransactionType.ADJUSTMENT_IN,
            TransactionType.ADJUSTMENT_OUT,
            TransactionType.STOCK_CORRECTION,
            TransactionType.DAMAGE,
            TransactionType.OTHER_IN,
            TransactionType.OTHER_OUT -> "AD"
            TransactionType.REVERSAL -> "RV"
        }
    }

    private fun allocateTransactionCode(type: TransactionType, timestamp: Long, transaction: Transaction): String {
        val prefix = getTransactionPrefix(type)
        val fy = getFinancialYear(timestamp)
        val counterId = "${prefix}_$fy"
        val counterRef = firestore.collection("transaction_counters").document(counterId)
        val counterSnapshot = transaction.get(counterRef)

        val currentNum = if (counterSnapshot.exists()) {
            counterSnapshot.getLong("currentNumber") ?: 0L
        } else {
            0L
        }
        val nextNum = currentNum + 1
        transaction.set(counterRef, mapOf("currentNumber" to nextNum), SetOptions.merge())

        val formattedNum = if (nextNum < 1000) {
            String.format(Locale.US, "%03d", nextNum)
        } else {
            nextNum.toString()
        }
        return "$prefix-$formattedNum/$fy"
    }

    private suspend fun checkAndTriggerAlerts(itemId: Long) {
        val ctx = context ?: return
        try {
            val itemDocRef = getItemDocumentReference(itemId) ?: return
            val doc = itemDocRef.get().await()
            if (doc.exists()) {
                val docId = doc.id
                val numId = getDocNumericId(doc, docId)
                val code = doc.safeString("code")
                val name = doc.safeString("name")
                val categoryId = doc.safeLong("categoryId")
                val categoryName = doc.safeString("categoryName")
                val brandId = doc.safeLong("brandId")
                val brandName = doc.safeString("brandName")
                val unitId = doc.safeLong("unitId")
                val unitSymbol = doc.safeString("unitSymbol")
                val gsm = doc.safeInt("gsm")
                val size = doc.safeString("size")
                val shopStock = doc.safeInt("shopStock")
                val godownStock = doc.safeInt("godownStock")
                val minStock = doc.safeInt("minimumStock", 10)
                val isActive = doc.safeBoolean("isActive", true)
                val createdAt = doc.safeLong("createdAt", System.currentTimeMillis())
                val updatedAt = doc.safeLong("updatedAt", System.currentTimeMillis())

                val paperItem = PaperItem(
                    id = numId,
                    code = code,
                    name = name,
                    categoryId = categoryId,
                    categoryName = categoryName,
                    brandId = brandId,
                    brandName = brandName,
                    unitId = unitId,
                    unitSymbol = unitSymbol,
                    gsm = gsm,
                    size = size,
                    shopStock = shopStock,
                    godownStock = godownStock,
                    minimumStock = minStock,
                    isActive = isActive,
                    createdAt = createdAt,
                    updatedAt = updatedAt
                )
                InventoryAlertManager.evaluateAndDispatchAlert(ctx, firestore, paperItem)
            }
        } catch (_: Exception) {}
    }

    private suspend fun getItemDocumentReference(itemId: Long): DocumentReference? {
        val snapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val doc = snapshot.documents.find { doc ->
            getDocId(doc) == itemId || 
            doc.safeLong("id") == itemId || 
            doc.id == itemId.toString() || 
            doc.safeString("code").equals(itemId.toString(), ignoreCase = true)
        }
        return doc?.reference
    }

    suspend fun getTransactionById(id: Long): StockTransaction? {
        val txns = getAllTransactionsFlow().firstOrNull() ?: emptyList()
        return txns.find { it.id == id }
    }

    // ==========================================================================
    // 1. FINANCIAL YEAR & CALENDAR HELPERS (April 1 to March 31)
    // ==========================================================================

    fun getFinancialYearStart(timestamp: Long = System.currentTimeMillis()): String {
        val calendar = Calendar.getInstance(Locale.US).apply { timeInMillis = timestamp }
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // 1-based (Jan=1, Apr=4)
        val fyStartYear = if (month < 4) year - 1 else year
        return String.format(Locale.US, "%d-04-01", fyStartYear)
    }

    fun getFinancialYearEnd(financialYearStart: String): String {
        return try {
            val parts = financialYearStart.split("-")
            val startYear = parts[0].toInt()
            String.format(Locale.US, "%d-03-31", startYear + 1)
        } catch (_: Exception) {
            "2026-03-31"
        }
    }

    fun getFinancialYearStartTimestamp(financialYearStart: String): Long {
        return try {
            val parts = financialYearStart.split("-")
            Calendar.getInstance(Locale.US).apply {
                set(parts[0].toInt(), Calendar.APRIL, 1, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } catch (_: Exception) {
            0L
        }
    }

    fun getFinancialYearEndTimestamp(financialYearStart: String): Long {
        return try {
            val parts = financialYearStart.split("-")
            val endYear = parts[0].toInt() + 1
            Calendar.getInstance(Locale.US).apply {
                set(endYear, Calendar.MARCH, 31, 23, 59, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    // ==========================================================================
    // 2. CENTRAL STOCK CALCULATION ENGINE
    // ==========================================================================

    data class StockBalance(
        val shopOpening: Int,
        val godownOpening: Int,
        val shopCurrent: Int,
        val godownCurrent: Int
    )

    data class StockEffect(val shopDelta: Int, val godownDelta: Int)

    private fun signedEffect(
        transactionType: String,
        quantity: Int,
        location: String? = null,
        sourceLocation: String? = null,
        destinationLocation: String? = null
    ): StockEffect {
        if (quantity <= 0) return StockEffect(0, 0)
        var shop = 0
        var godown = 0
        when (transactionType) {
            "OPENING_STOCK", "STOCK_ENTRY", "PURCHASE", "RETURN", "SALES_RETURN",
            "ADJUSTMENT_ADD", "OTHER_IN", "ADJUSTMENT_IN" -> {
                if (location == "GODOWN") godown += quantity else shop += quantity
            }
            "SALE", "PURCHASE_RETURN", "ADJUSTMENT_SUBTRACT", "DAMAGE", "OTHER_OUT" -> {
                if (location == "GODOWN") godown -= quantity else shop -= quantity
            }
            "GODOWN_TO_SHOP_TRANSFER", "TRANSFER_OUT", "TRANSFER_IN" -> {
                val from = sourceLocation ?: if (transactionType == "GODOWN_TO_SHOP_TRANSFER") "GODOWN" else location
                val to = destinationLocation ?: if (transactionType == "GODOWN_TO_SHOP_TRANSFER") "SHOP" else location
                if (from == "SHOP") shop -= quantity else if (from == "GODOWN") godown -= quantity
                if (to == "SHOP") shop += quantity else if (to == "GODOWN") godown += quantity
            }
            "REVERSAL" -> Unit
        }
        return StockEffect(shop, godown)
    }

    private fun applyEffect(balance: StockBalance, effect: StockEffect): StockBalance =
        balance.copy(
            shopCurrent = balance.shopCurrent + effect.shopDelta,
            godownCurrent = balance.godownCurrent + effect.godownDelta
        )

    private fun updateMaterializedStock(
        transaction: Transaction,
        itemRef: DocumentReference,
        balance: StockBalance,
        now: Long = System.currentTimeMillis()
    ) {
        transaction.update(itemRef, mapOf(
            "shopStock" to balance.shopCurrent,
            "shop_stock" to balance.shopCurrent,
            "godownStock" to balance.godownCurrent,
            "godown_stock" to balance.godownCurrent,
            "updatedAt" to now
        ))
    }

    private fun getSignedEffect(doc: DocumentSnapshot): StockEffect = signedEffect(
        transactionType = doc.getString("transactionType").orEmpty(),
        quantity = doc.getLong("quantity")?.toInt() ?: 0,
        location = doc.getString("location"),
        sourceLocation = doc.getString("sourceLocation"),
        destinationLocation = doc.getString("destinationLocation")
    )

    fun calculateStockFromLedger(
        itemId: Long,
        financialYearStart: String,
        transactions: List<DocumentSnapshot>,
        excludedTransactionId: Long? = null,
        transactionOverride: DocumentSnapshot? = null,
        itemDoc: DocumentSnapshot? = null
    ): StockBalance {
        val fyStartMs = getFinancialYearStartTimestamp(financialYearStart)
        val fyEndMs = getFinancialYearEndTimestamp(financialYearStart)

        val shopOpening: Int
        val godownOpening: Int
        var shopDelta = 0
        var godownDelta = 0

        val openingShopDoc = transactions.find { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            !isReversed && txnType == "OPENING_STOCK" && (doc.getString("location") ?: "SHOP") == "SHOP"
        }
        val openingGodownDoc = transactions.find { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            !isReversed && txnType == "OPENING_STOCK" && doc.getString("location") == "GODOWN"
        }

        shopOpening = openingShopDoc?.getLong("quantity")?.toInt() 
            ?: itemDoc?.safeInt("openingShopStock") 
            ?: itemDoc?.safeInt("shopStock") 
            ?: 0

        godownOpening = openingGodownDoc?.getLong("quantity")?.toInt() 
            ?: itemDoc?.safeInt("openingGodownStock") 
            ?: itemDoc?.safeInt("godownStock") 
            ?: 0

        val validTxns = transactions.filter { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            if (isReversed || txnType == "REVERSAL" || txnType == "OPENING_STOCK") return@filter false

            val docIdNum = getDocNumericId(doc, doc.id)
            if (excludedTransactionId != null && (docIdNum == excludedTransactionId || doc.id == excludedTransactionId.toString())) {
                return@filter false
            }

            val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
            timestamp in fyStartMs..fyEndMs
        }.toMutableList()

        if (transactionOverride != null) {
            val overrideId = getDocNumericId(transactionOverride, transactionOverride.id)
            validTxns.removeAll { getDocNumericId(it, it.id) == overrideId || it.id == transactionOverride.id }
            validTxns.add(transactionOverride)
        }

        validTxns.sortBy { it.getLong("timestamp") ?: 0L }

        Log.d("StockRepository", "LEDGER CALC START [itemId=$itemId, FY=$financialYearStart]: OpeningShop=$shopOpening, OpeningGodown=$godownOpening")

        for (doc in validTxns) {
            val txnType = doc.getString("transactionType").orEmpty()
            val effect = getSignedEffect(doc)
            shopDelta += effect.shopDelta
            godownDelta += effect.godownDelta

            Log.d("StockRepository", "  -> Txn [type=$txnType, loc=${doc.getString("location")}, qty=${doc.getLong("quantity")}] -> Delta[Shop=${effect.shopDelta}, Godown=${effect.godownDelta}]")
        }

        val shopCurrent = shopOpening + shopDelta
        val godownCurrent = godownOpening + godownDelta

        if (shopCurrent < 0 || godownCurrent < 0) {
            Log.w("StockRepository", "NEGATIVE STOCK DETECTED for item $itemId (FY $financialYearStart): Shop=$shopCurrent, Godown=$godownCurrent")
        }

        Log.d("StockRepository", "LEDGER CALC END [itemId=$itemId, FY=$financialYearStart]: ShopCurrent=$shopCurrent, GodownCurrent=$godownCurrent")
        return StockBalance(
            shopOpening = shopOpening,
            godownOpening = godownOpening,
            shopCurrent = shopCurrent,
            godownCurrent = godownCurrent
        )
    }

    // ==========================================================================
    // 3. RECORD OPENING STOCK (Rule 3)
    // ==========================================================================

    suspend fun recordOpeningStock(
        itemId: Long,
        shopQty: Int,
        godownQty: Int,
        remarks: String,
        currentUser: User,
        clientRequestId: String = UUID.randomUUID().toString(),
        selectedTimestamp: Long = System.currentTimeMillis()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.MANAGE_ITEMS)) {
            return Result.failure(Exception("Unauthorized to set opening stock."))
        }
        if (shopQty < 0 || godownQty < 0) {
            return Result.failure(Exception("Stock quantities cannot be negative."))
        }

        val fyStart = getFinancialYearStart(selectedTimestamp)
        val fyEnd = getFinancialYearEnd(fyStart)
        val fyStartMs = getFinancialYearStartTimestamp(fyStart)
        val itemDocRef = getItemDocumentReference(itemId)
            ?: return Result.failure(Exception("Paper item not found."))
        
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS)
            .whereEqualTo("itemId", itemId)
            .get()
            .await()

        return try {
            val numericTxnId = firestore.runTransaction { transaction ->
                val itemDoc = transaction.get(itemDocRef)

                val activeOpenings = txnsSnapshot.documents.filter {
                    it.getString("transactionType") == "OPENING_STOCK" &&
                    it.getString("financialYearStart") == fyStart &&
                    !(it.getBoolean("isReversed") ?: false)
                }
                val existingShop = activeOpenings.firstOrNull { it.getString("location") == "SHOP" }
                val existingGodown = activeOpenings.firstOrNull { it.getString("location") == "GODOWN" }

                val shopCode = existingShop?.getString("transactionCode") ?: allocateTransactionCode(TransactionType.OPENING_STOCK, fyStartMs, transaction)
                val godownCode = existingGodown?.getString("transactionCode") ?: allocateTransactionCode(TransactionType.OPENING_STOCK, fyStartMs, transaction)

                val now = System.currentTimeMillis()
                val shopDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS)
                    .document(existingShop?.id ?: "${clientRequestId}_SHOP")
                val godownDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS)
                    .document(existingGodown?.id ?: "${clientRequestId}_GODOWN")

                val shopData = hashMapOf<String, Any?>(
                    "id" to (existingShop?.getLong("id") ?: generateUniqueNumericId(shopDocRef.id)),
                    "docId" to shopDocRef.id,
                    "transactionCode" to shopCode,
                    "clientRequestId" to (existingShop?.getString("clientRequestId") ?: "${clientRequestId}_SHOP"),
                    "timestamp" to fyStartMs,
                    "itemId" to itemId,
                    "itemCode" to itemDoc.safeString("code"),
                    "itemName" to itemDoc.safeString("name"),
                    "transactionType" to "OPENING_STOCK",
                    "location" to "SHOP",
                    "quantity" to shopQty,
                    "financialYearStart" to fyStart,
                    "financialYearEnd" to fyEnd,
                    "userId" to currentUser.id,
                    "username" to currentUser.username,
                    "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "Opening Stock for SHOP (FY $fyStart): $shopQty" },
                    "isReversed" to false,
                    "createdAt" to (existingShop?.getLong("createdAt") ?: now),
                    "updatedAt" to now
                )
                val godownData = hashMapOf<String, Any?>(
                    "id" to (existingGodown?.getLong("id") ?: generateUniqueNumericId(godownDocRef.id)),
                    "docId" to godownDocRef.id,
                    "transactionCode" to godownCode,
                    "clientRequestId" to (existingGodown?.getString("clientRequestId") ?: "${clientRequestId}_GODOWN"),
                    "timestamp" to fyStartMs,
                    "itemId" to itemId,
                    "itemCode" to itemDoc.safeString("code"),
                    "itemName" to itemDoc.safeString("name"),
                    "transactionType" to "OPENING_STOCK",
                    "location" to "GODOWN",
                    "quantity" to godownQty,
                    "financialYearStart" to fyStart,
                    "financialYearEnd" to fyEnd,
                    "userId" to currentUser.id,
                    "username" to currentUser.username,
                    "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "Opening Stock for GODOWN (FY $fyStart): $godownQty" },
                    "isReversed" to false,
                    "createdAt" to (existingGodown?.getLong("createdAt") ?: now),
                    "updatedAt" to now
                )

                transaction.set(shopDocRef, shopData, SetOptions.merge())
                transaction.set(godownDocRef, godownData, SetOptions.merge())

                shopData["id"] as Long
            }.await()

            recalculateItemStock(itemId, fyStart)

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(numericTxnId)
        } catch (ex: Exception) {
            Result.failure(Exception(ex.localizedMessage ?: "Failed to record opening stock."))
        }
    }

    // ==========================================================================
    // 4. TRANSACTION RECORDING METHODS (IDEMPOTENT & ATOMIC)
    // ==========================================================================

    suspend fun recordStockEntry(
        itemId: Long, location: StockLocation, quantity: Int, remarks: String,
        currentUser: User, clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.STOCK_ENTRY)) return Result.failure(Exception("Unauthorized to perform stock entry."))
        if (quantity <= 0) return Result.failure(Exception("Stock entry quantity must be greater than 0."))
        val txnDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Paper item not found."))
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).whereEqualTo("itemId", itemId).get().await()
        return try {
            val id = firestore.runTransaction { transaction ->
                val existing = transaction.get(txnDocRef)
                if (existing.exists()) return@runTransaction existing.getLong("id") ?: generateUniqueNumericId(clientRequestId)
                val item = transaction.get(itemDocRef)
                val fy = getFinancialYearStart(System.currentTimeMillis())
                val before = calculateStockFromLedger(itemId, fy, txnsSnapshot.documents, itemDoc = item)
                val effect = signedEffect(TransactionType.STOCK_ENTRY.name, quantity, location.name)
                val after = applyEffect(before, effect)
                val now = System.currentTimeMillis()
                val code = allocateTransactionCode(TransactionType.STOCK_ENTRY, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)
                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to txnDocRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to item.safeString("code"), "itemName" to item.safeString("name"),
                    "transactionType" to TransactionType.STOCK_ENTRY.name, "location" to location.name, "quantity" to quantity,
                    "financialYearStart" to fy, "shopStockBefore" to before.shopCurrent, "shopStockAfter" to after.shopCurrent,
                    "godownStockBefore" to before.godownCurrent, "godownStockAfter" to after.godownCurrent,
                    "userId" to currentUser.id, "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "Stock Entry (+) $quantity units into ${location.name}." }, "isReversed" to false
                )
                transaction.set(txnDocRef, data)
                updateMaterializedStock(transaction, itemDocRef, after, now)
                id
            }.await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(id)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to record stock entry.")) }
    }

    suspend fun recordStockTransfer(
        itemId: Long, fromLocation: StockLocation, toLocation: StockLocation, quantity: Int, remarks: String,
        currentUser: User, clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.TRANSFER_STOCK)) return Result.failure(Exception("Unauthorized to transfer stock."))
        if (quantity <= 0) return Result.failure(Exception("Transfer quantity must be greater than 0."))
        if (fromLocation == toLocation) return Result.failure(Exception("Source and destination locations cannot be the same."))
        val txnDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Paper item not found."))
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).whereEqualTo("itemId", itemId).get().await()
        return try {
            val id = firestore.runTransaction { transaction ->
                val existing = transaction.get(txnDocRef)
                if (existing.exists()) return@runTransaction existing.getLong("id") ?: generateUniqueNumericId(clientRequestId)
                val item = transaction.get(itemDocRef)
                val fy = getFinancialYearStart(System.currentTimeMillis())
                val before = calculateStockFromLedger(itemId, fy, txnsSnapshot.documents, itemDoc = item)
                val available = if (fromLocation == StockLocation.SHOP) before.shopCurrent else before.godownCurrent
                if (available < quantity) throw Exception("Insufficient ${fromLocation.name} Stock! Available: $available, Requested: $quantity.")
                val effect = signedEffect(TransactionType.GODOWN_TO_SHOP_TRANSFER.name, quantity, sourceLocation = fromLocation.name, destinationLocation = toLocation.name)
                val after = applyEffect(before, effect)
                val now = System.currentTimeMillis()
                val code = allocateTransactionCode(TransactionType.GODOWN_TO_SHOP_TRANSFER, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)
                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to txnDocRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to item.safeString("code"), "itemName" to item.safeString("name"),
                    "transactionType" to TransactionType.GODOWN_TO_SHOP_TRANSFER.name, "sourceLocation" to fromLocation.name,
                    "destinationLocation" to toLocation.name, "quantity" to quantity, "financialYearStart" to fy,
                    "shopStockBefore" to before.shopCurrent, "shopStockAfter" to after.shopCurrent,
                    "godownStockBefore" to before.godownCurrent, "godownStockAfter" to after.godownCurrent,
                    "userId" to currentUser.id, "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "Stock transfer of $quantity units from ${fromLocation.name} to ${toLocation.name}." },
                    "isReversed" to false
                )
                transaction.set(txnDocRef, data)
                updateMaterializedStock(transaction, itemDocRef, after, now)
                id
            }.await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(id)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to record stock transfer.")) }
    }

    suspend fun recordGodownToShopTransfer(
        itemId: Long,
        quantity: Int,
        remarks: String,
        currentUser: User,
        clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        return recordStockTransfer(itemId, StockLocation.GODOWN, StockLocation.SHOP, quantity, remarks, currentUser, clientRequestId)
    }

    suspend fun recordSale(
        itemId: Long, location: StockLocation = StockLocation.SHOP, quantity: Int, saleType: SaleType, remarks: String,
        currentUser: User, clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.RECORD_SALE)) return Result.failure(Exception("Unauthorized to record sale."))
        if (quantity <= 0) return Result.failure(Exception("Sale quantity must be greater than 0."))
        val txnDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Selected paper item not found."))
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).whereEqualTo("itemId", itemId).get().await()
        return try {
            val id = firestore.runTransaction { transaction ->
                val existing = transaction.get(txnDocRef)
                if (existing.exists()) return@runTransaction existing.getLong("id") ?: generateUniqueNumericId(clientRequestId)
                val item = transaction.get(itemDocRef)
                val fy = getFinancialYearStart(System.currentTimeMillis())
                val before = calculateStockFromLedger(itemId, fy, txnsSnapshot.documents, itemDoc = item)
                val available = if (location == StockLocation.SHOP) before.shopCurrent else before.godownCurrent

                Log.d("SALE_DEBUG", "itemId=$itemId, firestoreShopStock=${item.safeInt("shopStock")}, viewModelShopStock=${before.shopCurrent}, requestedQuantity=$quantity, validationShopStock=$available, afterSaleStock=${if (location == StockLocation.SHOP) before.shopCurrent - quantity else before.godownCurrent - quantity}")

                if (available < quantity) throw Exception("Insufficient ${location.name} Stock! Available: $available, Requested: $quantity.")
                val after = applyEffect(before, signedEffect(TransactionType.SALE.name, quantity, location.name))
                val now = System.currentTimeMillis()
                val code = allocateTransactionCode(TransactionType.SALE, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)
                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to txnDocRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to item.safeString("code"), "itemName" to item.safeString("name"),
                    "transactionType" to TransactionType.SALE.name, "saleType" to saleType.name, "location" to location.name, "quantity" to quantity,
                    "financialYearStart" to fy, "shopStockBefore" to before.shopCurrent, "shopStockAfter" to after.shopCurrent,
                    "godownStockBefore" to before.godownCurrent, "godownStockAfter" to after.godownCurrent,
                    "userId" to currentUser.id, "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "${saleType.displayName} from ${location.name} stock." }, "isReversed" to false
                )
                transaction.set(txnDocRef, data)
                updateMaterializedStock(transaction, itemDocRef, after, now)
                id
            }.await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(id)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to record sale.")) }
    }

    suspend fun recordReturn(
        itemId: Long, location: StockLocation = StockLocation.SHOP, quantity: Int, remarks: String,
        currentUser: User, clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.RECORD_RETURN)) return Result.failure(Exception("Unauthorized to record return."))
        if (quantity <= 0) return Result.failure(Exception("Return quantity must be greater than 0."))
        val txnDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Paper item not found."))
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).whereEqualTo("itemId", itemId).get().await()
        return try {
            val id = firestore.runTransaction { transaction ->
                val existing = transaction.get(txnDocRef)
                if (existing.exists()) return@runTransaction existing.getLong("id") ?: generateUniqueNumericId(clientRequestId)
                val item = transaction.get(itemDocRef)
                val fy = getFinancialYearStart(System.currentTimeMillis())
                val before = calculateStockFromLedger(itemId, fy, txnsSnapshot.documents, itemDoc = item)
                val after = applyEffect(before, signedEffect(TransactionType.RETURN.name, quantity, location.name))
                val now = System.currentTimeMillis()
                val code = allocateTransactionCode(TransactionType.RETURN, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)
                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to txnDocRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to item.safeString("code"), "itemName" to item.safeString("name"),
                    "transactionType" to TransactionType.RETURN.name, "location" to location.name, "quantity" to quantity,
                    "financialYearStart" to fy, "shopStockBefore" to before.shopCurrent, "shopStockAfter" to after.shopCurrent,
                    "godownStockBefore" to before.godownCurrent, "godownStockAfter" to after.godownCurrent,
                    "userId" to currentUser.id, "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "Return of $quantity units into ${location.name}." }, "isReversed" to false
                )
                transaction.set(txnDocRef, data)
                updateMaterializedStock(transaction, itemDocRef, after, now)
                id
            }.await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(id)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to record return.")) }
    }

    suspend fun recordAdjustment(
        itemId: Long, location: StockLocation, isAddition: Boolean, quantity: Int, remarks: String,
        currentUser: User, clientRequestId: String = UUID.randomUUID().toString()
    ): Result<Long> {
        if (!currentUser.hasPermission(Permission.STOCK_ADJUSTMENT)) return Result.failure(Exception("Unauthorized to perform stock adjustment."))
        if (quantity <= 0) return Result.failure(Exception("Adjustment quantity must be greater than 0."))
        val txnDocRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Paper item not found."))
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).whereEqualTo("itemId", itemId).get().await()
        return try {
            val id = firestore.runTransaction { transaction ->
                val existing = transaction.get(txnDocRef)
                if (existing.exists()) return@runTransaction existing.getLong("id") ?: generateUniqueNumericId(clientRequestId)
                val item = transaction.get(itemDocRef)
                val fy = getFinancialYearStart(System.currentTimeMillis())
                val before = calculateStockFromLedger(itemId, fy, txnsSnapshot.documents, itemDoc = item)
                val available = if (location == StockLocation.SHOP) before.shopCurrent else before.godownCurrent
                if (!isAddition && available < quantity) throw Exception("Adjustment subtract exceeds current ${location.name} stock ($available).")
                val type = if (isAddition) TransactionType.ADJUSTMENT_ADD.name else TransactionType.ADJUSTMENT_SUBTRACT.name
                val after = applyEffect(before, signedEffect(type, quantity, location.name))
                val now = System.currentTimeMillis()
                val typeEnum = if (isAddition) TransactionType.ADJUSTMENT_ADD else TransactionType.ADJUSTMENT_SUBTRACT
                val code = allocateTransactionCode(typeEnum, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)
                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to txnDocRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to item.safeString("code"), "itemName" to item.safeString("name"),
                    "transactionType" to type, "location" to location.name, "quantity" to quantity, "financialYearStart" to fy,
                    "shopStockBefore" to before.shopCurrent, "shopStockAfter" to after.shopCurrent,
                    "godownStockBefore" to before.godownCurrent, "godownStockAfter" to after.godownCurrent,
                    "userId" to currentUser.id, "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to remarks.ifBlank { "${type} at ${location.name}." }, "isReversed" to false
                )
                transaction.set(txnDocRef, data)
                updateMaterializedStock(transaction, itemDocRef, after, now)
                id
            }.await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(id)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to record stock adjustment.")) }
    }

    // ==========================================================================
    // 5. UPDATE TRANSACTION (Rule 7)
    // ==========================================================================

    suspend fun updateTransaction(
        targetTxnId: Long, newQuantity: Int, newRemarks: String, newReferenceId: String?,
        newItemId: Long? = null, newLocation: StockLocation? = null, user: User
    ): Result<Unit> {
        if (newQuantity <= 0) return Result.failure(Exception("Transaction quantity must be greater than 0."))
        val allSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).get().await()
        val doc = allSnapshot.documents.find { getDocId(it) == targetTxnId }
            ?: return Result.failure(Exception("Transaction not found."))

        val txnType = doc.getString("transactionType").orEmpty()
        if (txnType == "OPENING_STOCK") return Result.failure(Exception("Opening stock cannot be edited via standard transaction update. Use Opening Stock screen."))
        if (doc.getBoolean("isReversed") == true) return Result.failure(Exception("Cannot edit a reversed transaction."))

        val oldItemId = doc.getLong("itemId") ?: return Result.failure(Exception("Old transaction item ID missing."))
        val newId = newItemId ?: oldItemId
        val fy = getFinancialYearStart(doc.getLong("timestamp") ?: System.currentTimeMillis())

        return try {
            firestore.runTransaction { transaction ->
                val txnRef = transaction.get(doc.reference).reference
                val updates = mutableMapOf<String, Any?>(
                    "quantity" to newQuantity,
                    "referenceId" to (newReferenceId ?: doc.getString("referenceId") ?: ""),
                    "remarks" to newRemarks,
                    "itemId" to newId,
                    "updatedAt" to System.currentTimeMillis()
                )
                if (newLocation != null) {
                    updates["location"] = newLocation.name
                }
                transaction.update(txnRef, updates)
            }.await()

            reconcileItemLedger(oldItemId, fy)
            if (newId != oldItemId) {
                reconcileItemLedger(newId, fy)
            }
            val affectedItemIds = setOf(oldItemId, newId)

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            affectedItemIds.forEach { checkAndTriggerAlerts(it) }
            Result.success(Unit)
        } catch (ex: Exception) { Result.failure(Exception("Failed to update transaction: ${ex.localizedMessage}")) }
    }

    // ==========================================================================
    // 6. DELETE / REVERSE TRANSACTION (Rule 8)
    // ==========================================================================

    suspend fun deleteTransaction(id: Long, currentUser: User): Result<Unit> {
        if (!currentUser.hasPermission(Permission.MANAGE_ITEMS)) {
            return Result.failure(Exception("Unauthorized to delete transactions."))
        }
        val allSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).get().await()
        val doc = allSnapshot.documents.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Transaction not found."))

        val txnType = doc.getString("transactionType").orEmpty()
        if (txnType == "OPENING_STOCK") {
            return Result.failure(Exception("Opening stock cannot be deleted. Edit it from the Opening Stock screen."))
        }

        val itemId = doc.getLong("itemId") ?: return Result.failure(Exception("Invalid transaction item ID."))
        val fy = getFinancialYearStart(doc.getLong("timestamp") ?: System.currentTimeMillis())

        val balanceAfter = calculateStockFromLedger(itemId, fy, allSnapshot.documents, excludedTransactionId = id)
        if (balanceAfter.shopCurrent < 0 || balanceAfter.godownCurrent < 0) {
            return Result.failure(Exception("Deletion would result in negative stock."))
        }

        return try {
            doc.reference.delete().await()
            reconcileItemLedger(itemId, fy)

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception(ex.localizedMessage ?: "Failed to delete transaction."))
        }
    }

    suspend fun reverseTransaction(txnId: Long, currentUser: User, reason: String): Result<Long> {
        if (!currentUser.hasPermission(Permission.MANAGE_ITEMS)) return Result.failure(Exception("Unauthorized to reverse transactions."))
        val allSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS).get().await()
        val doc = allSnapshot.documents.find { getDocId(it) == txnId } ?: return Result.failure(Exception("Transaction not found."))
        val txnType = doc.getString("transactionType").orEmpty()
        if (txnType == "OPENING_STOCK") return Result.failure(Exception("Opening stock cannot be deleted. Edit it from the Opening Stock screen."))
        if (doc.getBoolean("isReversed") == true) return Result.failure(Exception("Transaction is already reversed (idempotent operation)."))

        val itemId = doc.getLong("itemId") ?: return Result.failure(Exception("Invalid transaction item ID."))
        val quantity = doc.getLong("quantity")?.toInt() ?: 0
        val itemDocRef = getItemDocumentReference(itemId) ?: return Result.failure(Exception("Paper item not found."))
        val fy = getFinancialYearStart(doc.getLong("timestamp") ?: System.currentTimeMillis())
        val balanceAfter = calculateStockFromLedger(itemId, fy, allSnapshot.documents, excludedTransactionId = txnId)
        if (balanceAfter.shopCurrent < 0 || balanceAfter.godownCurrent < 0) return Result.failure(Exception("Reversal would create negative stock."))

        val clientRequestId = UUID.randomUUID().toString()
        val reversalRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document(clientRequestId)

        return try {
            val numericTxnId = firestore.runTransaction { transaction ->
                val itemDoc = transaction.get(itemDocRef)
                val now = System.currentTimeMillis()
                val code = allocateTransactionCode(TransactionType.REVERSAL, now, transaction)
                val id = generateUniqueNumericId(clientRequestId)

                val data = hashMapOf<String, Any?>(
                    "id" to id, "docId" to reversalRef.id, "transactionCode" to code, "clientRequestId" to clientRequestId,
                    "timestamp" to now, "itemId" to itemId, "itemCode" to itemDoc.safeString("code"), "itemName" to doc.safeString("itemName"),
                    "transactionType" to "REVERSAL", "quantity" to quantity,
                    "financialYearStart" to fy, "shopStockAfter" to balanceAfter.shopCurrent,
                    "godownStockAfter" to balanceAfter.godownCurrent, "userId" to currentUser.id,
                    "username" to currentUser.username, "userRole" to currentUser.role.name,
                    "remarks" to "Reversal of txn #${doc.getString("transactionCode")}: $reason",
                    "isReversed" to false, "originalTransactionId" to txnId, "reversedTransactionId" to txnId
                )
                transaction.update(doc.reference, mapOf("isReversed" to true, "updatedAt" to now))
                transaction.set(reversalRef, data)
                updateMaterializedStock(transaction, itemDocRef, balanceAfter, now)
                id
            }.await()

            recalculateItemStock(itemId, fy)

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            checkAndTriggerAlerts(itemId)
            Result.success(numericTxnId)
        } catch (ex: Exception) { Result.failure(Exception(ex.localizedMessage ?: "Failed to reverse transaction.")) }
    }

    // ==========================================================================
    // 7. TRANSACTIONS FLOW & RECONCILIATION
    // ==========================================================================

    fun getAllTransactionsFlow(): Flow<List<StockTransaction>> = callbackFlow {
        val listenerRegistration = firestore.collection(FirestoreCollections.TRANSACTIONS)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("StockRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val transactions = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val docId = doc.id
                        val numId = (getDocNumericId(doc, docId)).coerceAtLeast(1L)
                        val txnCode = doc.getString("transactionCode").orEmpty()
                        val clientReqId = doc.getString("clientRequestId").orEmpty()
                        val timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                        val itemId = doc.getLong("itemId") ?: 0L
                        val itemCode = doc.safeString("itemCode")
                        val itemName = doc.safeString("itemName")

                        val txnTypeStr = doc.getString("transactionType").orEmpty()
                        val txnType = try { TransactionType.valueOf(txnTypeStr) } catch (_: Exception) { 
                            if (txnTypeStr == "OPENING_STOCK") TransactionType.OPENING else TransactionType.SALE 
                        }

                        val saleTypeStr = doc.getString("saleType")
                        val saleType = saleTypeStr?.let { try { SaleType.valueOf(it) } catch (_: Exception) { null } }

                        val locStr = doc.getString("location")
                        val location = locStr?.let { try { StockLocation.valueOf(it) } catch (_: Exception) { null } }

                        val srcLocStr = doc.getString("sourceLocation")
                        val sourceLocation = srcLocStr?.let { try { StockLocation.valueOf(it) } catch (_: Exception) { null } }

                        val destLocStr = doc.getString("destinationLocation")
                        val destinationLocation = destLocStr?.let { try { StockLocation.valueOf(it) } catch (_: Exception) { null } }

                        val quantity = doc.getLong("quantity")?.toInt() ?: 0
                        val shopStockBefore = doc.getLong("shopStockBefore")?.toInt() ?: 0
                        val shopStockAfter = doc.getLong("shopStockAfter")?.toInt() ?: 0
                        val godownStockBefore = doc.getLong("godownStockBefore")?.toInt() ?: 0
                        val godownStockAfter = doc.getLong("godownStockAfter")?.toInt() ?: 0

                        val userId = doc.getLong("userId") ?: 0L
                        val username = doc.safeString("username")
                        val userRoleStr = doc.safeString("userRole", UserRole.STAFF.name)
                        val userRole = try { UserRole.valueOf(userRoleStr) } catch (_: Exception) { UserRole.STAFF }

                        val remarks = doc.safeString("remarks")
                        val isReversed = doc.getBoolean("isReversed") ?: false
                        val reversedTxnId = doc.getLong("reversedTransactionId") ?: doc.getLong("originalTransactionId")

                        StockTransaction(
                            id = numId,
                            transactionCode = txnCode,
                            clientRequestId = clientReqId,
                            timestamp = timestamp,
                            itemId = itemId,
                            itemCode = itemCode,
                            itemName = itemName,
                            transactionType = txnType,
                            saleType = saleType,
                            location = location,
                            sourceLocation = sourceLocation,
                            destinationLocation = destinationLocation,
                            quantity = quantity,
                            shopStockBefore = shopStockBefore,
                            shopStockAfter = shopStockAfter,
                            godownStockBefore = godownStockBefore,
                            godownStockAfter = godownStockAfter,
                            userId = userId,
                            username = username,
                            userRole = userRole,
                            remarks = remarks,
                            isReversed = isReversed,
                            reversedTransactionId = reversedTxnId
                        )
                    } catch (_: Exception) {
                        null
                    }
                } ?: emptyList()

                trySend(transactions)
            }

        awaitClose {
            listenerRegistration.remove()
        }
    }

    suspend fun reconcileItemLedger(itemId: Long, financialYearStart: String) {
        val fyStart = financialYearStart.ifBlank { getFinancialYearStart(System.currentTimeMillis()) }
        Log.d("StockRepository", "Reconciling ledger for itemId=$itemId for FY $fyStart")
        val itemDocRef = getItemDocumentReference(itemId) ?: return
        val itemDoc = itemDocRef.get().await()
        val txnsSnapshot = firestore.collection(FirestoreCollections.TRANSACTIONS)
            .whereEqualTo("itemId", itemId)
            .get()
            .await()

        val openingShopDoc = txnsSnapshot.documents.find { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            !isReversed && txnType == "OPENING_STOCK" && (doc.getString("location") ?: "SHOP") == "SHOP"
        }
        val openingGodownDoc = txnsSnapshot.documents.find { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            !isReversed && txnType == "OPENING_STOCK" && doc.getString("location") == "GODOWN"
        }

        val shopOpening = openingShopDoc?.getLong("quantity")?.toInt() 
            ?: itemDoc.safeInt("openingShopStock", itemDoc.safeInt("shopStock", 0))

        val godownOpening = openingGodownDoc?.getLong("quantity")?.toInt() 
            ?: itemDoc.safeInt("openingGodownStock", itemDoc.safeInt("godownStock", 0))

        var runningShop = shopOpening
        var runningGodown = godownOpening

        val sortedTxns = txnsSnapshot.documents.filter { doc ->
            val isReversed = doc.getBoolean("isReversed") ?: false
            val txnType = doc.getString("transactionType").orEmpty()
            !isReversed && txnType != "REVERSAL" && txnType != "OPENING_STOCK"
        }.sortedBy { it.getLong("timestamp") ?: 0L }

        val batch = firestore.batch()
        for (doc in sortedTxns) {
            val txnType = doc.getString("transactionType").orEmpty()
            val qty = doc.getLong("quantity")?.toInt() ?: 0
            val loc = doc.getString("location")
            val src = doc.getString("sourceLocation")
            val dest = doc.getString("destinationLocation")

            val shopBefore = runningShop
            val godownBefore = runningGodown

            val effect = signedEffect(txnType, qty, loc, src, dest)
            runningShop += effect.shopDelta
            runningGodown += effect.godownDelta

            val shopAfter = runningShop
            val godownAfter = runningGodown

            batch.update(doc.reference, mapOf(
                "shopStockBefore" to shopBefore,
                "shopStockAfter" to shopAfter,
                "godownStockBefore" to godownBefore,
                "godownStockAfter" to godownAfter,
                "updatedAt" to System.currentTimeMillis()
            ))
        }

        batch.update(itemDocRef, mapOf(
            "shopStock" to runningShop.coerceAtLeast(0),
            "godownStock" to runningGodown.coerceAtLeast(0),
            "updatedAt" to System.currentTimeMillis()
        ))

        batch.commit().await()
    }

    suspend fun recalculateItemStock(itemId: Long, financialYearStart: String? = null): Result<Pair<Int, Int>> {
        val fyStart = financialYearStart ?: getFinancialYearStart(System.currentTimeMillis())
        return try {
            reconcileItemLedger(itemId, fyStart)
            val itemDocRef = getItemDocumentReference(itemId)
            val itemDoc = itemDocRef?.get()?.await()
            Result.success(Pair(itemDoc?.safeInt("shopStock") ?: 0, itemDoc?.safeInt("godownStock") ?: 0))
        } catch (ex: Exception) {
            Result.failure(Exception(ex.localizedMessage ?: "Failed to recalculate stock."))
        }
    }

    suspend fun resetTransactionCounters(currentUser: User): Result<Unit> {
        if (currentUser.role != UserRole.ADMIN) {
            return Result.failure(Exception("Only ADMIN can reset transaction counters."))
        }
        return try {
            val countersSnapshot = firestore.collection("transaction_counters").get().await()
            val batch = firestore.batch()
            for (doc in countersSnapshot.documents) {
                batch.set(doc.reference, mapOf("currentNumber" to 0L), SetOptions.merge())
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to reset counters: ${ex.localizedMessage}"))
        }
    }

}
