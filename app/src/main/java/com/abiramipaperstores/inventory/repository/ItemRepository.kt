package com.abiramipaperstores.inventory.repository

import android.util.Log
import com.abiramipaperstores.inventory.backup.CloudflareD1SyncHelper
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.abiramipaperstores.inventory.models.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class ItemRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    private fun getFinancialYear(timestamp: Long = System.currentTimeMillis()): String {
        val calendar = Calendar.getInstance(Locale.US).apply { timeInMillis = timestamp }
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1 // 1-based (Jan=1, Apr=4)
        val fyStartYear = if (month < 4) year - 1 else year
        val shortStart = fyStartYear % 100
        val shortEnd = (fyStartYear + 1) % 100
        return String.format(Locale.US, "%02d-%02d", shortStart, shortEnd)
    }

    private suspend fun allocateCode(prefix: String, timestamp: Long): String {
        val fy = getFinancialYear(timestamp)
        val counterId = "${prefix}_$fy"
        val counterRef = firestore.collection("transaction_counters").document(counterId)
        return firestore.runTransaction { transaction ->
            val snapshot = transaction.get(counterRef)
            val currentNum = if (snapshot.exists()) snapshot.getLong("currentNumber") ?: 0L else 0L
            val nextNum = currentNum + 1
            transaction.set(counterRef, mapOf("currentNumber" to nextNum), SetOptions.merge())
            val formatted = if (nextNum < 1000) String.format(Locale.US, "%03d", nextNum) else nextNum.toString()
            "$prefix-$formatted/$fy"
        }.await()
    }

    fun getAllPaperItemsFlow(): Flow<List<PaperItem>> = callbackFlow {
        val listenerRegistration = firestore.collection(FirestoreCollections.ITEMS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("ItemRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val itemsList = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val docId = doc.id
                        val code = doc.safeString("code")
                        val name = doc.safeString("name")
                        val categoryId = doc.safeLong("categoryId")
                        val categoryName = doc.safeString("categoryName")
                        val brandId = if (doc.contains("brandId") && doc.get("brandId") != null) doc.safeLong("brandId") else null
                        val brandName = doc.safeString("brandName")
                        val unitId = doc.safeLong("unitId")
                        val unitSymbol = doc.safeString("unitSymbol")
                        val gsm = doc.safeInt("gsm")
                        val size = doc.safeString("size")
                        val shopStock = doc.readShopStock()
                        val godownStock = doc.readGodownStock()
                        Log.d("StockDebug", "INVENTORY MAPPED: docId=${doc.id}, name=$name, shopStock=$shopStock, godownStock=$godownStock")
                        val openingShopStock = doc.safeInt("openingShopStock", 0)
                        val openingGodownStock = doc.safeInt("openingGodownStock", 0)
                        val openingYear = doc.safeInt("openingYear", 2026)
                        val minimumStock = doc.safeInt("minimumStock", doc.safeInt("reorderLevel", 10))
                        val isActive = doc.safeBoolean("isActive", true)
                        val createdAt = doc.safeLong("createdAt", System.currentTimeMillis())
                        val updatedAt = doc.safeLong("updatedAt", System.currentTimeMillis())

                        val numericId = getDocNumericId(doc, docId)

                        PaperItem(
                            id = numericId,
                            code = code,
                            name = name,
                            categoryId = categoryId,
                            categoryName = categoryName.ifBlank { "Uncategorized" },
                            brandId = brandId,
                            brandName = brandName.ifBlank { "Generic" },
                            unitId = unitId,
                            unitSymbol = unitSymbol.ifBlank { "unit" },
                            gsm = gsm,
                            size = size,
                            openingShopStock = openingShopStock,
                            openingGodownStock = openingGodownStock,
                            openingYear = openingYear,
                            shopStock = shopStock,
                            godownStock = godownStock,
                            minimumStock = minimumStock,
                            isActive = isActive,
                            createdAt = createdAt,
                            updatedAt = updatedAt
                        )
                    } catch (_: Exception) {
                        null
                    }
                } ?: emptyList()

                val sortedItems = itemsList.sortedBy { it.name.trim().lowercase() }
                trySend(sortedItems)
            }

        awaitClose {
            listenerRegistration.remove()
        }
    }

    suspend fun getPaperItemById(id: Long): PaperItem? {
        val items = getAllPaperItemsFlow().firstOrNull() ?: emptyList()
        return items.find { it.id == id }
    }

    suspend fun addPaperItem(
        code: String,
        name: String,
        categoryId: Long,
        brandId: Long?,
        unitId: Long,
        gsm: Int,
        size: String,
        openingShopStock: Int,
        openingGodownStock: Int,
        minimumStock: Int,
        currentUser: User
    ): Result<Long> {
        val cleanCode = code.trim().uppercase()
        val cleanName = name.trim()

        if (cleanCode.isBlank() || cleanName.isBlank()) {
            return Result.failure(Exception("Item Code and Paper Name are required."))
        }

        val categories = getAllCategoriesFlow().firstOrNull() ?: emptyList()
        val brands = getAllBrandsFlow().firstOrNull() ?: emptyList()
        val units = getAllUnitsFlow().firstOrNull() ?: emptyList()

        val catName = categories.find { it.id == categoryId }?.name ?: "Uncategorized"
        val brandName = brandId?.let { id -> brands.find { it.id == id }?.name } ?: "Generic"
        val unitSymbol = units.find { it.id == unitId }?.symbol ?: "unit"

        val docRef = firestore.collection(FirestoreCollections.ITEMS).document()
        val docId = docRef.id
        val numericId = generateUniqueNumericId(docId)
        val now = System.currentTimeMillis()

        val itemData = hashMapOf<String, Any?>(
            "id" to numericId,
            "docId" to docId,
            "code" to cleanCode,
            "name" to cleanName,
            "categoryId" to categoryId,
            "categoryName" to catName,
            "brandId" to brandId,
            "brandName" to brandName,
            "unitId" to unitId,
            "unitSymbol" to unitSymbol,
            "gsm" to gsm,
            "size" to size.trim(),
            "openingShopStock" to openingShopStock.coerceAtLeast(0),
            "openingGodownStock" to openingGodownStock.coerceAtLeast(0),
            "openingYear" to Calendar.getInstance().get(Calendar.YEAR),
            "shopStock" to openingShopStock.coerceAtLeast(0),
            "godownStock" to openingGodownStock.coerceAtLeast(0),
            "minimumStock" to minimumStock.coerceAtLeast(1),
            "reorderLevel" to minimumStock.coerceAtLeast(1),
            "isActive" to true,
            "createdAt" to now,
            "updatedAt" to now
        )

        return try {
            docRef.set(itemData).await()

            val fyStart = "2026-04-01" // or calculate based on fyStr
            if (openingShopStock > 0) {
                val shopTxnRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document("${docId}_SHOP")
                val code = allocateCode("OS", now)
                val shopTxnData = hashMapOf<String, Any?>(
                    "id" to generateUniqueNumericId(shopTxnRef.id),
                    "docId" to shopTxnRef.id,
                    "transactionCode" to code,
                    "clientRequestId" to "${docId}_SHOP",
                    "timestamp" to now,
                    "itemId" to numericId,
                    "itemCode" to cleanCode,
                    "itemName" to cleanName,
                    "transactionType" to "OPENING_STOCK",
                    "location" to "SHOP",
                    "quantity" to openingShopStock,
                    "financialYearStart" to fyStart,
                    "userId" to currentUser.id,
                    "username" to currentUser.username,
                    "userRole" to currentUser.role.name,
                    "remarks" to "Initial Opening Stock for SHOP",
                    "isReversed" to false,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                shopTxnRef.set(shopTxnData).await()
            }

            if (openingGodownStock > 0) {
                val godownTxnRef = firestore.collection(FirestoreCollections.TRANSACTIONS).document("${docId}_GODOWN")
                val code = allocateCode("OS", now)
                val godownTxnData = hashMapOf<String, Any?>(
                    "id" to generateUniqueNumericId(godownTxnRef.id),
                    "docId" to godownTxnRef.id,
                    "transactionCode" to code,
                    "clientRequestId" to "${docId}_GODOWN",
                    "timestamp" to now,
                    "itemId" to numericId,
                    "itemCode" to cleanCode,
                    "itemName" to cleanName,
                    "transactionType" to "OPENING_STOCK",
                    "location" to "GODOWN",
                    "quantity" to openingGodownStock,
                    "financialYearStart" to fyStart,
                    "userId" to currentUser.id,
                    "username" to currentUser.username,
                    "userRole" to currentUser.role.name,
                    "remarks" to "Initial Opening Stock for GODOWN",
                    "isReversed" to false,
                    "createdAt" to now,
                    "updatedAt" to now
                )
                godownTxnRef.set(godownTxnData).await()
            }

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(numericId)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to add paper item: ${ex.localizedMessage}"))
        }
    }

    suspend fun updatePaperItem(
        id: Long,
        code: String,
        name: String,
        categoryId: Long,
        brandId: Long?,
        unitId: Long,
        gsm: Int,
        size: String,
        minimumStock: Int,
        currentUser: User
    ): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val doc = itemsSnapshot.documents.find {
            getDocId(it) == id
        } ?: return Result.failure(Exception("Paper item not found."))

        val categories = getAllCategoriesFlow().firstOrNull() ?: emptyList()
        val brands = getAllBrandsFlow().firstOrNull() ?: emptyList()
        val units = getAllUnitsFlow().firstOrNull() ?: emptyList()

        val catName = categories.find { it.id == categoryId }?.name ?: "Uncategorized"
        val brandName = brandId?.let { bId -> brands.find { it.id == bId }?.name } ?: "Generic"
        val unitSymbol = units.find { it.id == unitId }?.symbol ?: "unit"

        val now = System.currentTimeMillis()
        val updates = hashMapOf<String, Any?>(
            "code" to code.trim().uppercase(),
            "name" to name.trim(),
            "categoryId" to categoryId,
            "categoryName" to catName,
            "brandId" to brandId,
            "brandName" to brandName,
            "unitId" to unitId,
            "unitSymbol" to unitSymbol,
            "gsm" to gsm,
            "size" to size.trim(),
            "minimumStock" to minimumStock.coerceAtLeast(1),
            "reorderLevel" to minimumStock.coerceAtLeast(1),
            "updatedAt" to now
        )

        return try {
            doc.reference.update(updates).await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update item: ${ex.localizedMessage}"))
        }
    }

    suspend fun deletePaperItem(id: Long, currentUser: User): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val doc = itemsSnapshot.documents.find {
            getDocId(it) == id
        } ?: return Result.failure(Exception("Paper item not found."))

        return try {
            doc.reference.delete().await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to delete item: ${ex.localizedMessage}"))
        }
    }

    suspend fun toggleItemActiveStatus(id: Long, newActiveState: Boolean, currentUser: User): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val doc = itemsSnapshot.documents.find {
            getDocId(it) == id
        } ?: return Result.failure(Exception("Paper item not found."))

        return try {
            doc.reference.update("isActive", newActiveState, "updatedAt", System.currentTimeMillis()).await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to toggle status: ${ex.localizedMessage}"))
        }
    }

    // Realtime Categories
    fun getAllCategoriesFlow(): Flow<List<Category>> = callbackFlow {
        val listener = firestore.collection(FirestoreCollections.CATEGORIES)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("ItemRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val numId = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L)
                        Category(
                            id = numId,
                            name = doc.getString("name").orEmpty(),
                            description = doc.getString("description").orEmpty(),
                            isActive = doc.getBoolean("isActive") ?: true
                        )
                    } catch (_: Exception) { null }
                } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun addCategory(name: String, description: String): Long {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            throw IllegalArgumentException("Category name cannot be empty.")
        }
        val snapshot = firestore.collection(FirestoreCollections.CATEGORIES).get().await()
        val duplicate = snapshot.documents.find {
            it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true)
        }
        if (duplicate != null) {
            throw IllegalArgumentException("A category with the name '$cleanName' already exists.")
        }

        val docRef = firestore.collection(FirestoreCollections.CATEGORIES).document()
        val numId = generateUniqueNumericId(docRef.id)

        val catData = hashMapOf<String, Any?>(
            "id" to numId,
            "name" to cleanName,
            "description" to description.trim(),
            "isActive" to true
        )

        docRef.set(catData).await()
        try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
        return numId
    }

    // Realtime Brands
    fun getAllBrandsFlow(): Flow<List<Brand>> = callbackFlow {
        val listener = firestore.collection(FirestoreCollections.BRANDS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("ItemRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val numId = (doc.getLong("id") ?: doc.id.hashCode().toLong()).coerceAtLeast(1L)
                        Brand(
                            id = numId,
                            name = doc.getString("name").orEmpty(),
                            isActive = doc.getBoolean("isActive") ?: true
                        )
                    } catch (_: Exception) { null }
                } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun addBrand(name: String): Long {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            throw IllegalArgumentException("Brand name cannot be empty.")
        }
        val snapshot = firestore.collection(FirestoreCollections.BRANDS).get().await()
        val duplicate = snapshot.documents.find {
            it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true)
        }
        if (duplicate != null) {
            throw IllegalArgumentException("A brand with the name '$cleanName' already exists.")
        }

        val docRef = firestore.collection(FirestoreCollections.BRANDS).document()
        val numId = generateUniqueNumericId(docRef.id)

        val brandData = hashMapOf<String, Any?>(
            "id" to numId,
            "name" to cleanName,
            "isActive" to true
        )

        docRef.set(brandData).await()
        try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
        return numId
    }

    // Realtime Units
    fun getAllUnitsFlow(): Flow<List<PaperUnit>> = callbackFlow {
        val listener = firestore.collection(FirestoreCollections.UNITS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("ItemRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val numId = getDocNumericId(doc, doc.id)
                        PaperUnit(
                            id = numId,
                            name = doc.safeString("name"),
                            symbol = doc.safeString("symbol"),
                            isActive = doc.safeBoolean("isActive", true)
                        )
                    } catch (_: Exception) { null }
                } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun addUnit(name: String, symbol: String): Long {
        val cleanName = name.trim()
        val cleanSymbol = symbol.trim()
        if (cleanName.isBlank() || cleanSymbol.isBlank()) {
            throw IllegalArgumentException("Unit name and symbol cannot be empty.")
        }
        val snapshot = firestore.collection(FirestoreCollections.UNITS).get().await()
        val duplicate = snapshot.documents.find {
            it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true) ||
            it.getString("symbol").orEmpty().trim().equals(cleanSymbol, ignoreCase = true)
        }
        if (duplicate != null) {
            throw IllegalArgumentException("A unit with this name or symbol already exists.")
        }

        val docRef = firestore.collection(FirestoreCollections.UNITS).document()
        val numId = generateUniqueNumericId(docRef.id)

        val unitData = hashMapOf<String, Any?>(
            "id" to numId,
            "name" to cleanName,
            "symbol" to cleanSymbol,
            "isActive" to true
        )

        docRef.set(unitData).await()
        try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
        return numId
    }

    // Update & Delete Categories
    suspend fun updateCategory(id: Long, name: String, description: String): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(Exception("Category name cannot be empty."))
        }

        val snapshot = firestore.collection(FirestoreCollections.CATEGORIES).get().await()
        val existingCategories = snapshot.documents
        val duplicate = existingCategories.find {
            getDocId(it) != id &&
            it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true)
        }
        if (duplicate != null) {
            return Result.failure(Exception("A category with the name '$cleanName' already exists."))
        }

        val doc = existingCategories.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Category not found."))

        val updates = mapOf(
            "name" to cleanName,
            "description" to description.trim()
        )

        return try {
            doc.reference.update(updates).await()

            // Update categoryName in all items referencing this categoryId
            val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
            val batch = firestore.batch()
            var hasUpdates = false
            for (itemDoc in itemsSnapshot.documents) {
                val catId = itemDoc.getLong("categoryId") ?: 0L
                if (catId == id) {
                    batch.update(itemDoc.reference, "categoryName", cleanName)
                    hasUpdates = true
                }
            }
            if (hasUpdates) {
                batch.commit().await()
            }

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update category: ${ex.localizedMessage}"))
        }
    }

    suspend fun deleteCategory(id: Long): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val dependentItems = itemsSnapshot.documents.filter { (it.getLong("categoryId") ?: 0L) == id }
        if (dependentItems.isNotEmpty()) {
            return Result.failure(Exception("Cannot delete category because ${dependentItems.size} items are assigned to it."))
        }

        val snapshot = firestore.collection(FirestoreCollections.CATEGORIES).get().await()
        val doc = snapshot.documents.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Category not found."))

        return try {
            doc.reference.delete().await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to delete category: ${ex.localizedMessage}"))
        }
    }

    // Update & Delete Brands
    suspend fun updateBrand(id: Long, name: String): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(Exception("Brand name cannot be empty."))
        }

        val snapshot = firestore.collection(FirestoreCollections.BRANDS).get().await()
        val existingBrands = snapshot.documents
        val duplicate = existingBrands.find {
            getDocId(it) != id &&
            it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true)
        }
        if (duplicate != null) {
            return Result.failure(Exception("A brand with the name '$cleanName' already exists."))
        }

        val doc = existingBrands.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Brand not found."))

        return try {
            doc.reference.update("name", cleanName).await()

            // Update brandName in all items referencing this brandId
            val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
            val batch = firestore.batch()
            var hasUpdates = false
            for (itemDoc in itemsSnapshot.documents) {
                val bId = itemDoc.getLong("brandId") ?: -1L
                if (bId == id) {
                    batch.update(itemDoc.reference, "brandName", cleanName)
                    hasUpdates = true
                }
            }
            if (hasUpdates) {
                batch.commit().await()
            }

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update brand: ${ex.localizedMessage}"))
        }
    }

    suspend fun deleteBrand(id: Long): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val dependentItems = itemsSnapshot.documents.filter { (it.getLong("brandId") ?: -1L) == id }
        if (dependentItems.isNotEmpty()) {
            return Result.failure(Exception("Cannot delete brand because ${dependentItems.size} items are assigned to it."))
        }

        val snapshot = firestore.collection(FirestoreCollections.BRANDS).get().await()
        val doc = snapshot.documents.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Brand not found."))

        return try {
            doc.reference.delete().await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to delete brand: ${ex.localizedMessage}"))
        }
    }

    // Update & Delete Units
    suspend fun updateUnit(id: Long, name: String, symbol: String): Result<Unit> {
        val cleanName = name.trim()
        val cleanSymbol = symbol.trim()
        if (cleanName.isBlank() || cleanSymbol.isBlank()) {
            return Result.failure(Exception("Unit name and symbol cannot be empty."))
        }

        val snapshot = firestore.collection(FirestoreCollections.UNITS).get().await()
        val existingUnits = snapshot.documents
        val duplicate = existingUnits.find {
            getDocId(it) != id &&
            (it.getString("name").orEmpty().trim().equals(cleanName, ignoreCase = true) ||
             it.getString("symbol").orEmpty().trim().equals(cleanSymbol, ignoreCase = true))
        }
        if (duplicate != null) {
            return Result.failure(Exception("A unit with this name or symbol already exists."))
        }

        val doc = existingUnits.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Unit not found."))

        val updates = mapOf(
            "name" to cleanName,
            "symbol" to cleanSymbol
        )

        return try {
            doc.reference.update(updates).await()

            // Update unitSymbol in all items referencing this unitId
            val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
            val batch = firestore.batch()
            var hasUpdates = false
            for (itemDoc in itemsSnapshot.documents) {
                val uId = itemDoc.getLong("unitId") ?: 0L
                if (uId == id) {
                    batch.update(itemDoc.reference, "unitSymbol", cleanSymbol)
                    hasUpdates = true
                }
            }
            if (hasUpdates) {
                batch.commit().await()
            }

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update unit: ${ex.localizedMessage}"))
        }
    }

    suspend fun deleteUnit(id: Long): Result<Unit> {
        val itemsSnapshot = firestore.collection(FirestoreCollections.ITEMS).get().await()
        val dependentItems = itemsSnapshot.documents.filter { (it.getLong("unitId") ?: 0L) == id }
        if (dependentItems.isNotEmpty()) {
            return Result.failure(Exception("Cannot delete unit because ${dependentItems.size} items are assigned to it."))
        }

        val snapshot = firestore.collection(FirestoreCollections.UNITS).get().await()
        val doc = snapshot.documents.find { getDocId(it) == id }
            ?: return Result.failure(Exception("Unit not found."))

        return try {
            doc.reference.delete().await()
            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to delete unit: ${ex.localizedMessage}"))
        }
    }
}
