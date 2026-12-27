package com.abiramipaperstores.inventory.reports

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.repository.ItemRepository
import com.abiramipaperstores.inventory.repository.StockRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ReportCategory(val displayName: String) {
    TOTAL_REGISTER_ALL("Total Register (All)"),
    SALE_REGISTER("Sale Register"),
    RETURN_REGISTER("Return Register"),
    TRANSFER_REGISTER("Transfer Register"),
    STOCK_REGISTER("Stock Register"),
    ADJUSTMENT_REGISTER("Adjustment Register"),
    STOCK_REPORT("Stock Report"),
    MOVEMENT_REPORT("Stock Movement"),
    SALES_REPORT("Sales / Stock Out"),
    STOCK_IN_REPORT("Stock In"),
    TRANSFER_REPORT_LEGACY("Transfers"),
    RETURN_REPORT_LEGACY("Returns"),
    ADJUSTMENT_REPORT_LEGACY("Stock Adjustments"),
    LOW_STOCK_REPORT("Low Stock"),
    ITEM_WISE_REPORT("Item-Wise"),
    SHOP_STOCK_REPORT("Shop Stock"),
    GODOWN_STOCK_REPORT("Godown Stock")
}

enum class ReportDateFilter(val displayName: String) {
    ALL_TIME("All Time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    THIS_WEEK("This Week"),
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    CUSTOM("Custom Range")
}

data class DetailedReportFilterParams(
    val category: ReportCategory = ReportCategory.STOCK_REPORT,
    val dateFilter: ReportDateFilter = ReportDateFilter.ALL_TIME,
    val customFromDate: Long? = null,
    val customToDate: Long? = null,
    val selectedItemId: Long? = null,
    val selectedCategoryId: Long? = null,
    val selectedLocation: StockLocation? = null,
    val selectedTransactionType: TransactionType? = null,
    val searchQuery: String = "",
)

data class EnhancedReportSummaryStats(
    val totalTransactions: Int = 0,
    val totalQuantitySold: Int = 0,
    val uniqueItemsSold: Int = 0,
    val shopSalesQty: Int = 0,
    val godownSalesQty: Int = 0,
    val totalQuantityAdded: Int = 0,
    val shopStockInQty: Int = 0,
    val godownStockInQty: Int = 0,
    val totalTransferredQty: Int = 0,
    val godownToShopQty: Int = 0,
    val shopToGodownQty: Int = 0,
    val totalReturnedQty: Int = 0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0
)

class ReportsViewModel(
    itemRepository: ItemRepository,
    stockRepository: StockRepository,
    val currentUser: User?
) : ViewModel() {

    private val _filterParams = MutableStateFlow(DetailedReportFilterParams())
    val filterParams: StateFlow<DetailedReportFilterParams> = _filterParams.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val paperItems: StateFlow<List<PaperItem>> = itemRepository.getAllPaperItemsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<Category>> = itemRepository.getAllCategoriesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTransactions: StateFlow<List<StockTransaction>> = stockRepository.getAllTransactionsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredTransactions: StateFlow<List<StockTransaction>> = combine(
        allTransactions,
        _filterParams
    ) { txns, params ->
        val (startTime, endTime) = computeDateBoundaries(params.dateFilter, params.customFromDate, params.customToDate)

        txns.filter { t ->
            val matchesDate = (t.timestamp in startTime..endTime)

            val query = params.searchQuery.trim()
            val dateFormattedStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(t.timestamp))
            val matchesQuery = query.isBlank() ||
                    t.itemName.contains(query, ignoreCase = true) ||
                    t.itemCode.contains(query, ignoreCase = true) ||
                    t.transactionCode.contains(query, ignoreCase = true) ||
                    t.username.contains(query, ignoreCase = true) ||
                    t.userRole.name.contains(query, ignoreCase = true) ||
                    t.remarks.contains(query, ignoreCase = true) ||
                    (t.referenceId != null && t.referenceId.contains(query, ignoreCase = true)) ||
                    t.clientRequestId.contains(query, ignoreCase = true) ||
                    t.transactionType.displayName.contains(query, ignoreCase = true) ||
                    (t.saleType != null && t.saleType.displayName.contains(query, ignoreCase = true)) ||
                    (t.location != null && t.location.name.contains(query, ignoreCase = true)) ||
                    (t.sourceLocation != null && t.sourceLocation.name.contains(query, ignoreCase = true)) ||
                    (t.destinationLocation != null && t.destinationLocation.name.contains(query, ignoreCase = true)) ||
                    t.quantity.toString().contains(query) ||
                    t.shopStockBefore.toString().contains(query) ||
                    t.shopStockAfter.toString().contains(query) ||
                    t.godownStockBefore.toString().contains(query) ||
                    t.godownStockAfter.toString().contains(query) ||
                    dateFormattedStr.contains(query, ignoreCase = true) ||
                    (if (t.isReversed) "reversed" else "completed").contains(query, ignoreCase = true)

            val matchesItem = params.selectedItemId == null || t.itemId == params.selectedItemId
            val matchesLoc = params.selectedLocation == null || t.location == params.selectedLocation || t.sourceLocation == params.selectedLocation || t.destinationLocation == params.selectedLocation
            val matchesType = params.selectedTransactionType == null || t.transactionType == params.selectedTransactionType

            val matchesCategory = when (params.category) {
                ReportCategory.TOTAL_REGISTER_ALL -> true
                ReportCategory.SALE_REGISTER, ReportCategory.SALES_REPORT -> t.transactionType == TransactionType.SALE
                ReportCategory.RETURN_REGISTER, ReportCategory.RETURN_REPORT_LEGACY -> t.transactionType == TransactionType.RETURN
                ReportCategory.TRANSFER_REGISTER, ReportCategory.TRANSFER_REPORT_LEGACY -> t.transactionType == TransactionType.GODOWN_TO_SHOP_TRANSFER
                ReportCategory.STOCK_REGISTER, ReportCategory.STOCK_IN_REPORT -> t.transactionType == TransactionType.STOCK_ENTRY || t.transactionType == TransactionType.OPENING_STOCK
                ReportCategory.ADJUSTMENT_REGISTER, ReportCategory.ADJUSTMENT_REPORT_LEGACY -> t.transactionType == TransactionType.ADJUSTMENT_ADD || t.transactionType == TransactionType.ADJUSTMENT_SUBTRACT
                ReportCategory.STOCK_REPORT, ReportCategory.MOVEMENT_REPORT, ReportCategory.LOW_STOCK_REPORT -> true
                ReportCategory.ITEM_WISE_REPORT -> params.selectedItemId == null || t.itemId == params.selectedItemId
                ReportCategory.SHOP_STOCK_REPORT -> t.location == StockLocation.SHOP || t.sourceLocation == StockLocation.SHOP || t.destinationLocation == StockLocation.SHOP
                ReportCategory.GODOWN_STOCK_REPORT -> t.location == StockLocation.GODOWN || t.sourceLocation == StockLocation.GODOWN || t.destinationLocation == StockLocation.GODOWN
            }

            matchesDate && matchesQuery && matchesItem && matchesLoc && matchesType && matchesCategory
        }.sortedByDescending { it.timestamp }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredItems: StateFlow<List<PaperItem>> = combine(
        paperItems,
        _filterParams
    ) { items, params ->
        val (startTime, endTime) = computeDateBoundaries(params.dateFilter, params.customFromDate, params.customToDate)

        items.filter { item ->
            val matchesDate = (item.createdAt in startTime..endTime)

            val query = params.searchQuery.trim()
            val matchesQuery = query.isBlank() ||
                    item.name.contains(query, ignoreCase = true) ||
                    item.code.contains(query, ignoreCase = true) ||
                    item.categoryName.contains(query, ignoreCase = true) ||
                    item.brandName.contains(query, ignoreCase = true) ||
                    item.unitSymbol.contains(query, ignoreCase = true) ||
                    item.gsm.toString().contains(query) ||
                    item.size.contains(query, ignoreCase = true) ||
                    item.shopStock.toString().contains(query) ||
                    item.godownStock.toString().contains(query) ||
                    item.totalStock.toString().contains(query) ||
                    item.minimumStock.toString().contains(query) ||
                    item.stockStatus.displayName.contains(query, ignoreCase = true)

            val matchesCategory = params.selectedCategoryId == null || item.categoryId == params.selectedCategoryId
            val matchesItem = params.selectedItemId == null || item.id == params.selectedItemId

            val matchesReportCat = when (params.category) {
                ReportCategory.LOW_STOCK_REPORT -> item.isLowStock || item.isOutOfStock
                ReportCategory.SHOP_STOCK_REPORT -> item.shopStock > 0
                ReportCategory.GODOWN_STOCK_REPORT -> item.godownStock > 0
                else -> true
            }

            matchesDate && matchesQuery && matchesCategory && matchesItem && matchesReportCat
        }.let { list ->
            if (params.category == ReportCategory.LOW_STOCK_REPORT) {
                list.sortedBy { it.totalStock } // Sort lowest stock first
            } else {
                list
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summaryStats: StateFlow<EnhancedReportSummaryStats> = combine(
        filteredTransactions,
        paperItems
    ) { txns, items ->
        val validTxns = txns.filter { !it.isReversed }

        val sales = validTxns.filter { it.transactionType == TransactionType.SALE }
        val stockIns = validTxns.filter { it.transactionType == TransactionType.STOCK_ENTRY || it.transactionType == TransactionType.OPENING_STOCK }
        val transfers = validTxns.filter { it.transactionType == TransactionType.GODOWN_TO_SHOP_TRANSFER }
        val returns = validTxns.filter { it.transactionType == TransactionType.RETURN }

        EnhancedReportSummaryStats(
            totalTransactions = validTxns.size,
            totalQuantitySold = sales.sumOf { it.quantity },
            uniqueItemsSold = sales.map { it.itemId }.distinct().size,
            shopSalesQty = sales.asSequence().filter { it.location == StockLocation.SHOP }.sumOf { it.quantity },
            godownSalesQty = sales.asSequence().filter { it.location == StockLocation.GODOWN }.sumOf { it.quantity },
            totalQuantityAdded = stockIns.sumOf { it.quantity },
            shopStockInQty = stockIns.asSequence().filter { it.location == StockLocation.SHOP }.sumOf { it.quantity },
            godownStockInQty = stockIns.asSequence().filter { it.location == StockLocation.GODOWN }.sumOf { it.quantity },
            totalTransferredQty = transfers.sumOf { it.quantity } / 2,
            godownToShopQty = transfers.asSequence().filter { it.sourceLocation == StockLocation.GODOWN && it.destinationLocation == StockLocation.SHOP }.sumOf { it.quantity } / 2,
            shopToGodownQty = transfers.asSequence().filter { it.sourceLocation == StockLocation.SHOP && it.destinationLocation == StockLocation.GODOWN }.sumOf { it.quantity } / 2,
            totalReturnedQty = returns.sumOf { it.quantity },
            lowStockCount = items.count { it.isLowStock },
            outOfStockCount = items.count { it.isOutOfStock }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EnhancedReportSummaryStats())

    fun selectCategory(cat: ReportCategory) {
        _filterParams.value = _filterParams.value.copy(category = cat)
    }

    fun selectDateFilter(filter: ReportDateFilter) {
        _filterParams.value = _filterParams.value.copy(
            dateFilter = filter,
            customFromDate = null,
            customToDate = null
        )
    }

    fun setCustomDateRange(from: Long?, to: Long?) {
        if (from != null && to != null && from > to) {
            _errorMessage.value = "Invalid date range: From Date cannot be after To Date."
            return
        }
        _errorMessage.value = null
        _filterParams.value = _filterParams.value.copy(
            dateFilter = ReportDateFilter.CUSTOM,
            customFromDate = from,
            customToDate = to
        )
    }

    fun clearError() {
        _errorMessage.value = null
    }

    @Suppress("unused")
    fun selectItemFilter(itemId: Long?) {
        _filterParams.value = _filterParams.value.copy(selectedItemId = itemId)
    }

    @Suppress("unused")
    fun selectCategoryFilter(catId: Long?) {
        _filterParams.value = _filterParams.value.copy(selectedCategoryId = catId)
    }

    fun selectLocationFilter(loc: StockLocation?) {
        _filterParams.value = _filterParams.value.copy(selectedLocation = loc)
    }

    fun selectTransactionTypeFilter(type: TransactionType?) {
        _filterParams.value = _filterParams.value.copy(selectedTransactionType = type)
    }

    fun onSearchQueryChange(query: String) {
        _filterParams.value = _filterParams.value.copy(searchQuery = query)
    }

    fun exportCsv(context: Context) {
        viewModelScope.launch {
            val params = _filterParams.value
            val dateRangeStr = if (params.dateFilter == ReportDateFilter.CUSTOM && params.customFromDate != null && params.customToDate != null) {
                val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
                "${sdf.format(Date(params.customFromDate))} to ${sdf.format(Date(params.customToDate))}"
            } else {
                params.dateFilter.displayName
            }

            val file: File = if (params.category == ReportCategory.STOCK_REPORT || params.category == ReportCategory.LOW_STOCK_REPORT || params.category == ReportCategory.SHOP_STOCK_REPORT || params.category == ReportCategory.GODOWN_STOCK_REPORT) {
                ReportExportHelper.generateStockCsv(context, filteredItems.value, "${params.category.displayName} ($dateRangeStr)")
            } else {
                ReportExportHelper.generateTransactionCsv(
                    context,
                    filteredTransactions.value,
                    params.category.displayName,
                    dateRangeStr
                )
            }
            ReportExportHelper.shareFile(context, file, "text/csv")
        }
    }

    fun exportPdf(context: Context) {
        viewModelScope.launch {
            val params = _filterParams.value
            val dateRangeStr = if (params.dateFilter == ReportDateFilter.CUSTOM && params.customFromDate != null && params.customToDate != null) {
                val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
                "${sdf.format(Date(params.customFromDate))} to ${sdf.format(Date(params.customToDate))}"
            } else {
                params.dateFilter.displayName
            }

            val file: File = if (params.category == ReportCategory.STOCK_REPORT || params.category == ReportCategory.LOW_STOCK_REPORT || params.category == ReportCategory.SHOP_STOCK_REPORT || params.category == ReportCategory.GODOWN_STOCK_REPORT) {
                ReportExportHelper.generateStockPdf(
                    context,
                    filteredItems.value,
                    "${params.category.displayName} ($dateRangeStr)"
                )
            } else {
                ReportExportHelper.generateTransactionPdf(
                    context,
                    filteredTransactions.value,
                    params.category.displayName,
                    dateRangeStr
                )
            }
            ReportExportHelper.shareFile(context, file, "application/pdf")
        }
    }

    private fun computeDateBoundaries(
        filter: ReportDateFilter,
        customFrom: Long?,
        customTo: Long?
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance()

        return when (filter) {
            ReportDateFilter.ALL_TIME -> 0L to Long.MAX_VALUE
            ReportDateFilter.TODAY -> {
                cal.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                cal.timeInMillis to Long.MAX_VALUE
            }
            ReportDateFilter.YESTERDAY -> {
                cal.apply { add(Calendar.DAY_OF_YEAR, -1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                val start = cal.timeInMillis
                cal.apply { set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }
                val end = cal.timeInMillis
                start to end
            }
            ReportDateFilter.THIS_WEEK -> {
                cal.apply { set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                cal.timeInMillis to Long.MAX_VALUE
            }
            ReportDateFilter.THIS_MONTH -> {
                cal.apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                cal.timeInMillis to Long.MAX_VALUE
            }
            ReportDateFilter.LAST_MONTH -> {
                cal.apply { add(Calendar.MONTH, -1); set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                val start = cal.timeInMillis
                cal.apply { set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH)); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999) }
                val end = cal.timeInMillis
                start to end
            }
            ReportDateFilter.CUSTOM -> {
                val start = customFrom ?: 0L
                // Normalize end time to 23:59:59.999 of the selected 'to' day
                val end = customTo?.let { 
                    val c = Calendar.getInstance().apply { 
                        timeInMillis = it 
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    c.timeInMillis
                } ?: Long.MAX_VALUE
                start to end
            }
        }
    }
}
