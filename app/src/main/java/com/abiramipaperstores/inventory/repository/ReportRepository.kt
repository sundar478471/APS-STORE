package com.abiramipaperstores.inventory.repository

import com.abiramipaperstores.inventory.models.DashboardSummary
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.Calendar

class ReportRepository(
    private val itemRepository: ItemRepository,
    private val stockRepository: StockRepository,
) {

    fun getDashboardSummaryFlow(): Flow<DashboardSummary> {
        return combine(
            itemRepository.getAllPaperItemsFlow(),
            stockRepository.getAllTransactionsFlow()
        ) { items, transactions ->
            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val activeItems = items.filter { it.isActive }
            val totalItems = activeItems.size
            val shopTotal = activeItems.sumOf { it.shopStock }
            val godownTotal = activeItems.sumOf { it.godownStock }
            val grandTotal = shopTotal + godownTotal

            val lowStockItemsList = activeItems.filter { it.isLowStock }
            val outOfStockItemsList = activeItems.filter { it.isOutOfStock }

            val todayTxns = transactions.filter { (it.timestamp >= startOfToday) && !it.isReversed }

            val salesTodayCount = todayTxns.count {
                it.transactionType == TransactionType.SALE
            }

            val stockInTodayCount = todayTxns.filter {
                it.transactionType == TransactionType.STOCK_ENTRY || it.transactionType == TransactionType.OPENING_STOCK
            }.sumOf { it.quantity }

            val transfersTodayCount = todayTxns.count {
                it.transactionType == TransactionType.GODOWN_TO_SHOP_TRANSFER
            }

            val returnsTodayCount = todayTxns.asSequence().filter {
                it.transactionType == TransactionType.RETURN
            }.sumOf { it.quantity }

            DashboardSummary(
                totalItemTypesCount = totalItems,
                totalShopStock = shopTotal,
                totalGodownStock = godownTotal,
                grandTotalStock = grandTotal,
                lowStockItemCount = lowStockItemsList.size,
                outOfStockItemCount = outOfStockItemsList.size,
                salesTodayCount = salesTodayCount,
                stockInTodayCount = stockInTodayCount,
                transfersTodayCount = transfersTodayCount,
                returnsTodayCount = returnsTodayCount,
                lowStockItems = lowStockItemsList,
                outOfStockItems = outOfStockItemsList,
                recentTransactions = transactions.take(10)
            )
        }
    }

    @Suppress("unused")
    fun generateCsvStockReport(items: List<PaperItem>): String {
        val sb = StringBuilder()
        sb.append("Item Code,Item Name,Category,Brand,Size,GSM,Shop Stock,Godown Stock,Total Stock,Unit,Reorder Level,Low Stock Status\n")

        for (item in items) {
            val status = when {
                item.isOutOfStock -> "OUT OF STOCK"
                item.isLowStock -> "LOW STOCK"
                else -> "IN STOCK"
            }
            sb.append("\"${item.code}\",\"${item.name}\",\"${item.categoryName}\",\"${item.brandName}\",\"${item.size}\",${item.gsm},${item.shopStock},${item.godownStock},${item.totalStock},\"${item.unitSymbol}\",${item.reorderLevel},\"$status\"\n")
        }

        return sb.toString()
    }
}
