package com.abiramipaperstores.inventory.repository

import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.models.StockTransaction
import com.abiramipaperstores.inventory.models.TransactionType

/**
 * InnoventryStockEngine: Professional Inventory & Stock Calculation Engine
 * built from scratch following Innoventry Software inventory specifications.
 * 
 * Fundamental Formula:
 * Current Stock = Opening Stock + SUM(Stock-IN Movements) - SUM(Stock-OUT Movements)
 */
object InnoventryStockEngine {

    data class StockBalance(
        val shopOpening: Int,
        val godownOpening: Int,
        val shopCurrent: Int,
        val godownCurrent: Int
    ) {
        val totalCurrent: Int get() = shopCurrent + godownCurrent
        val totalOpening: Int get() = shopOpening + godownOpening
    }

    /**
     * Computes current stock for an item across Shop and Godown locations
     * using the exact Innoventry formula: Opening + IN - OUT.
     * 
     * Handles Add, Edit (via targetTxnId & newQuantity), and Delete (via deletedTxnId).
     */
    fun computeCurrentStock(
        openingShop: Int,
        openingGodown: Int,
        transactions: List<StockTransaction>,
        targetTxnId: Long? = null,
        newQuantity: Int? = null,
        deletedTxnId: Long? = null
    ): StockBalance {
        var shopDelta = 0
        var godownDelta = 0

        for (txn in transactions) {
            if (txn.isReversed) continue
            if (deletedTxnId != null && txn.id == deletedTxnId) continue

            val qty = if (targetTxnId != null && txn.id == targetTxnId && newQuantity != null) {
                newQuantity
            } else {
                txn.quantity
            }

            val loc = txn.location ?: StockLocation.SHOP
            val src = txn.sourceLocation
            val dest = txn.destinationLocation

            when (txn.transactionType) {
                // Stock OUT transactions (Decrease stock)
                TransactionType.SALE,
                TransactionType.ADJUSTMENT_SUBTRACT,
                TransactionType.ADJUSTMENT_OUT,
                TransactionType.PURCHASE_RETURN,
                TransactionType.DAMAGE,
                TransactionType.OTHER_OUT -> {
                    if (loc == StockLocation.SHOP) shopDelta -= qty else godownDelta -= qty
                }

                // Stock IN transactions (Increase stock)
                TransactionType.STOCK_ENTRY,
                TransactionType.PURCHASE,
                TransactionType.ADJUSTMENT_ADD,
                TransactionType.ADJUSTMENT_IN,
                TransactionType.RETURN,
                TransactionType.SALES_RETURN,
                TransactionType.OTHER_IN -> {
                    if (loc == StockLocation.SHOP) shopDelta += qty else godownDelta += qty
                }

                // Transfers (Godown <-> Shop or Location <-> Location)
                TransactionType.GODOWN_TO_SHOP_TRANSFER,
                TransactionType.TRANSFER_OUT,
                TransactionType.TRANSFER_IN -> {
                    val from = src ?: StockLocation.GODOWN
                    val to = dest ?: StockLocation.SHOP
                    if (from == StockLocation.SHOP) shopDelta -= qty else if (from == StockLocation.GODOWN) godownDelta -= qty
                    if (to == StockLocation.SHOP) shopDelta += qty else if (to == StockLocation.GODOWN) godownDelta += qty
                }

                TransactionType.OPENING,
                TransactionType.OPENING_STOCK,
                TransactionType.STOCK_CORRECTION,
                TransactionType.REVERSAL -> {
                    // Handled via opening stock base or explicit audit reversals
                }
            }
        }

        val shopCurrent = (openingShop + shopDelta).coerceAtLeast(0)
        val godownCurrent = (openingGodown + godownDelta).coerceAtLeast(0)

        return StockBalance(
            shopOpening = openingShop,
            godownOpening = openingGodown,
            shopCurrent = shopCurrent,
            godownCurrent = godownCurrent
        )
    }
}
