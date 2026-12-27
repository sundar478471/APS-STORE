package com.abiramipaperstores.inventory.models

import com.google.firebase.firestore.DocumentSnapshot
import java.util.UUID

enum class UserRole {
    ADMIN,
    STAFF,
    USER
}

enum class Permission(val displayName: String) {
    VIEW_DASHBOARD("View Dashboard"),
    VIEW_INVENTORY("View Inventory"),
    VIEW_SHOP_STOCK("View Shop Stock"),
    VIEW_GODOWN_STOCK("View Godown Stock"),
    RECORD_SALE("Record Sale"),
    RECORD_RETURN("Record Return"),
    TRANSFER_STOCK("Transfer Stock"),
    STOCK_ENTRY("Stock Entry"),
    STOCK_ADJUSTMENT("Stock Adjustment"),
    VIEW_STOCK_LEDGER("View Stock Ledger"),
    VIEW_REPORTS("View Reports"),
    EXPORT_REPORTS("Export Reports"),
    MANAGE_ITEMS("Manage Paper Items"),
    MANAGE_CATEGORIES_BRANDS("Manage Categories & Brands"),
    MANAGE_STAFF("Manage Staff Accounts"),
    REVERSE_TRANSACTION("Reverse Transactions"),
    SYSTEM_SETTINGS("System Settings")
}

data class User(
    val id: Long = 0,
    val uid: String = "",
    val username: String,
    val mobileNumber: String? = null,
    val email: String? = null,
    val fullName: String,
    val role: UserRole,
    val assignedPermissions: List<Permission> = emptyList(),
    val isActive: Boolean = true,
    val token: String? = null,
    val tokenExpiryTimestamp: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val lastLogin: Long? = null,
) {
    fun hasPermission(permission: Permission): Boolean {
        if (!isActive) return false
        return when (role) {
            UserRole.ADMIN -> true // Admin automatically has full access to all permissions
            UserRole.STAFF -> {
                // Staff has access to all operational features EXCEPT MANAGE_STAFF
                permission != Permission.MANAGE_STAFF
            }
            UserRole.USER -> {
                (permission == Permission.VIEW_DASHBOARD) || (permission == Permission.VIEW_INVENTORY)
            }
        }
    }

    companion object {
        val defaultStaffPermissions = listOf(
            Permission.VIEW_DASHBOARD,
            Permission.VIEW_INVENTORY,
            Permission.VIEW_SHOP_STOCK,
            Permission.VIEW_GODOWN_STOCK,
            Permission.RECORD_SALE,
            Permission.RECORD_RETURN,
            Permission.TRANSFER_STOCK,
            Permission.STOCK_ENTRY,
            Permission.STOCK_ADJUSTMENT,
            Permission.MANAGE_ITEMS,
            Permission.MANAGE_CATEGORIES_BRANDS,
            Permission.VIEW_STOCK_LEDGER,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_REPORTS,
            Permission.REVERSE_TRANSACTION
        )

        val assignableStaffPermissions = listOf(
            Permission.VIEW_INVENTORY,
            Permission.RECORD_SALE,
            Permission.RECORD_RETURN,
            Permission.TRANSFER_STOCK,
            Permission.STOCK_ENTRY,
            Permission.STOCK_ADJUSTMENT,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_REPORTS
        )
    }
}

enum class StockLocation {
    SHOP,
    GODOWN
}

enum class StockStatus(val displayName: String) {
    IN_STOCK("IN STOCK"),
    LOW_STOCK("LOW STOCK"),
    OUT_STOCK("OUT OF STOCK")
}

enum class InventoryFilter(val displayName: String) {
    ALL("ALL"),
    SHOP("SHOP"),
    GODOWN("GODOWN"),
    LOW_STOCK("LOW STOCK"),
    OUT_OF_STOCK("OUT OF STOCK")
}

enum class DateRangeFilter(val displayName: String) {
    ALL("All Time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 Days"),
    LAST_30_DAYS("Last 30 Days")
}

enum class SaleType(val displayName: String) {
    RETAIL_SALE("Retail Sale"),
    WHOLESALE_SALE("Wholesale Sale"),
    OFFICE_USE("Office Use"),
    SAMPLE("Sample"),
    DAMAGED("Damaged"),
    OTHER("Other")
}

enum class TransactionType(val displayName: String) {
    OPENING("Opening Stock"),
    OPENING_STOCK("Opening Stock"),
    PURCHASE("Purchase"),
    STOCK_ENTRY("Stock Entry"),
    SALE("Sale"),
    SALES_RETURN("Sales Return"),
    PURCHASE_RETURN("Purchase Return"),
    RETURN("Return"),
    TRANSFER_OUT("Transfer Out"),
    TRANSFER_IN("Transfer In"),
    GODOWN_TO_SHOP_TRANSFER("Godown → Shop Transfer"),
    ADJUSTMENT_IN("Adjustment In (+)"),
    ADJUSTMENT_OUT("Adjustment Out (-)"),
    ADJUSTMENT_ADD("Adjustment (+)"),
    ADJUSTMENT_SUBTRACT("Adjustment (-)"),
    STOCK_CORRECTION("Stock Correction"),
    DAMAGE("Damage / Wastage"),
    OTHER_IN("Other In"),
    OTHER_OUT("Other Out"),
    REVERSAL("Transaction Reversal")
}

data class StockMovement(
    val movementId: Long = 0L,
    val itemId: Long = 0L,
    val itemCode: String = "",
    val itemName: String = "",
    val transactionId: Long = 0L,
    val transactionType: TransactionType = TransactionType.SALE,
    val referenceNumber: String = "",
    val movementDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val quantity: Int = 0,
    val signedQuantity: Int = 0,
    val stockBefore: Int = 0,
    val stockAfter: Int = 0,
    val sourceRegister: String = "",
    val locationId: String = "SHOP",
    val locationName: String = "Shop",
    val unit: String = "unit",
    val performedBy: String = "",
    val remarks: String = "",
    val isReversal: Boolean = false,
    val reversesMovementId: Long? = null,
    val isActive: Boolean = true,
    val clientRequestId: String = ""
)

data class Category(
    val id: Long = 0,
    val name: String,
    val description: String = "",
    val isActive: Boolean = true
)

data class Brand(
    val id: Long = 0,
    val name: String,
    val isActive: Boolean = true
)

data class PaperUnit(
    val id: Long = 0,
    val name: String,
    val symbol: String,
    val isActive: Boolean = true
)

data class PaperItem(
    val id: Long = 0,
    val code: String,
    val name: String,
    val categoryId: Long,
    val categoryName: String = "",
    val brandId: Long? = null,
    val brandName: String = "",
    val unitId: Long,
    val unitSymbol: String = "",
    val gsm: Int = 0,
    val size: String = "",
    val openingShopStock: Int = 0,
    val openingGodownStock: Int = 0,
    val openingYear: Int = 2026,
    val shopStock: Int = 0,
    val godownStock: Int = 0,
    val minimumStock: Int = 10,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val totalStock: Int get() = shopStock + godownStock
    val reorderLevel: Int get() = minimumStock
    val isLowStock: Boolean get() = totalStock in 1..minimumStock
    val isOutOfStock: Boolean get() = totalStock <= 0
    val stockStatus: StockStatus get() = when {
        totalStock <= 0 -> StockStatus.OUT_STOCK
        totalStock <= minimumStock -> StockStatus.LOW_STOCK
        else -> StockStatus.IN_STOCK
    }
}

data class StockTransaction(
    val id: Long = 0,
    val transactionCode: String,
    val clientRequestId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val itemId: Long,
    val itemCode: String,
    val itemName: String,
    val transactionType: TransactionType,
    val saleType: SaleType? = null,
    val location: StockLocation? = null,
    val sourceLocation: StockLocation? = null,
    val destinationLocation: StockLocation? = null,
    val quantity: Int,
    val shopStockBefore: Int,
    val shopStockAfter: Int,
    val godownStockBefore: Int,
    val godownStockAfter: Int,
    val userId: Long,
    val username: String,
    val userRole: UserRole,
    val remarks: String = "",
    val referenceId: String? = null,
    val isReversed: Boolean = false,
    val reversedTransactionId: Long? = null,
    val openingDate: Long = System.currentTimeMillis(),
    val openingYear: Int = 2026
)

data class DashboardSummary(
    val totalItemTypesCount: Int = 0,
    val totalShopStock: Int = 0,
    val totalGodownStock: Int = 0,
    val grandTotalStock: Int = 0,
    val lowStockItemCount: Int = 0,
    val outOfStockItemCount: Int = 0,
    val salesTodayCount: Int = 0,
    val stockInTodayCount: Int = 0,
    val transfersTodayCount: Int = 0,
    val returnsTodayCount: Int = 0,
    val lowStockItems: List<PaperItem> = emptyList(),
    val outOfStockItems: List<PaperItem> = emptyList(),
    val recentTransactions: List<StockTransaction> = emptyList()
)

@Suppress("unused")
data class StockReport(
    val totalItems: Int,
    val totalShopStock: Int,
    val totalGodownStock: Int,
    val grandTotalStock: Int,
    val lowStockItems: List<PaperItem>,
    val transactionsSummary: Map<TransactionType, Int>
)

fun generateUniqueNumericId(seed: String): Long {
    val uuid = UUID.nameUUIDFromBytes(seed.toByteArray(Charsets.UTF_8))
    val bits = uuid.mostSignificantBits
    return if (bits == Long.MIN_VALUE) 1L else Math.abs(bits).coerceAtLeast(1L)
}

fun getDocNumericId(doc: DocumentSnapshot, seed: String): Long {
    return generateUniqueNumericId(seed.ifBlank { doc.id })
}

fun getDocId(doc: DocumentSnapshot): Long {
    return generateUniqueNumericId(doc.id)
}

fun DocumentSnapshot.safeLong(field: String, default: Long = 0L): Long {
    return try {
        when (val value = get(field)) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull() ?: default
            else -> default
        }
    } catch (_: Exception) {
        default
    }
}

fun DocumentSnapshot.safeInt(field: String, default: Int = 0): Int {
    return safeLong(field, default.toLong()).toInt()
}

fun DocumentSnapshot.safeBoolean(field: String, default: Boolean = true): Boolean {
    return try {
        when (val value = get(field)) {
            is Boolean -> value
            is String -> value.toBoolean()
            is Number -> value.toLong() != 0L
            else -> default
        }
    } catch (_: Exception) {
        default
    }
}

fun DocumentSnapshot.safeString(field: String, default: String = ""): String {
    return try {
        getString(field) ?: get(field)?.toString() ?: default
    } catch (_: Exception) {
        default
    }
}

fun DocumentSnapshot.readShopStock(default: Int = 0): Int {
    return safeInt("shopStock", safeInt("shop_stock", safeInt("openingShopStock", safeInt("openingStock", default))))
}

fun DocumentSnapshot.readGodownStock(default: Int = 0): Int {
    return safeInt("godownStock", safeInt("godown_stock", safeInt("openingGodownStock", default)))
}

interface StockMutator {
    fun adjust(shopDelta: Int, godownDelta: Int)
}
