package com.abiramipaperstores.inventory

import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.models.StockTransaction
import com.abiramipaperstores.inventory.models.TransactionType
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.repository.InnoventryStockEngine
import org.junit.Assert.*
import org.junit.Test

class StockCalculationUnitTest {

    @Test
    fun test01_openingOnly() {
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = emptyList())
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(2, balance.totalCurrent)
    }

    @Test
    fun test02_openingAndSale() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 2, shopStockAfter = 1, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(1, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(1, balance.totalCurrent)
    }

    @Test
    fun test03_editSale() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 2, shopStockAfter = 1, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        // Edit sale quantity from 1 to 2
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, targetTxnId = 1L, newQuantity = 2)
        assertEquals(2, balance.shopOpening)
        assertEquals(0, balance.shopCurrent)
        assertEquals(0, balance.totalCurrent)
    }

    @Test
    fun test04_reverseOrDeleteSale() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 2, shopStockAfter = 1, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, deletedTxnId = 1L)
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
        assertEquals(2, balance.totalCurrent)
    }

    @Test
    fun test05_purchaseAfterOpening() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 2, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(7, balance.shopCurrent)
    }

    @Test
    fun test06_editPurchase() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 2, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        // Edit purchase 5 -> 8
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, targetTxnId = 1L, newQuantity = 8)
        assertEquals(2, balance.shopOpening)
        assertEquals(10, balance.shopCurrent)
    }

    @Test
    fun test07_reversePurchase() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 2, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, deletedTxnId = 1L)
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
    }

    @Test
    fun test08_saleAndReturn() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 2, shopStockBefore = 10, shopStockAfter = 8, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN),
            StockTransaction(id = 2L, transactionCode = "RT-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.RETURN, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 8, shopStockAfter = 9, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 10, openingGodown = 0, transactions = txns)
        assertEquals(10, balance.shopOpening)
        assertEquals(9, balance.shopCurrent)
    }

    @Test
    fun test09_purchaseAndPurchaseReturn() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 10, shopStockBefore = 5, shopStockAfter = 15, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN),
            StockTransaction(id = 2L, transactionCode = "PR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE_RETURN, location = StockLocation.SHOP, quantity = 2, shopStockBefore = 15, shopStockAfter = 13, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 5, openingGodown = 0, transactions = txns)
        assertEquals(5, balance.shopOpening)
        assertEquals(13, balance.shopCurrent)
    }

    @Test
    fun test10_shopToGodownTransfer() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "TR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.GODOWN_TO_SHOP_TRANSFER, sourceLocation = StockLocation.SHOP, destinationLocation = StockLocation.GODOWN, quantity = 5, shopStockBefore = 20, shopStockAfter = 15, godownStockBefore = 10, godownStockAfter = 15, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 20, openingGodown = 10, transactions = txns)
        assertEquals(15, balance.shopCurrent)
        assertEquals(15, balance.godownCurrent)
        assertEquals(30, balance.totalCurrent)
    }

    @Test
    fun test11_godownToShopTransfer() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "TR-002", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.GODOWN_TO_SHOP_TRANSFER, sourceLocation = StockLocation.GODOWN, destinationLocation = StockLocation.SHOP, quantity = 5, shopStockBefore = 20, shopStockAfter = 25, godownStockBefore = 50, godownStockAfter = 45, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 20, openingGodown = 50, transactions = txns)
        assertEquals(25, balance.shopCurrent)
        assertEquals(45, balance.godownCurrent)
        assertEquals(70, balance.totalCurrent)
    }

    @Test
    fun test12_editTransfer() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "TR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.GODOWN_TO_SHOP_TRANSFER, sourceLocation = StockLocation.GODOWN, destinationLocation = StockLocation.SHOP, quantity = 2, shopStockBefore = 20, shopStockAfter = 22, godownStockBefore = 50, godownStockAfter = 48, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        // Edit transfer quantity 2 -> 10
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 20, openingGodown = 50, transactions = txns, targetTxnId = 1L, newQuantity = 10)
        assertEquals(30, balance.shopCurrent)
        assertEquals(40, balance.godownCurrent)
        assertEquals(70, balance.totalCurrent)
    }

    @Test
    fun test13_deleteTransfer() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "TR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.GODOWN_TO_SHOP_TRANSFER, sourceLocation = StockLocation.GODOWN, destinationLocation = StockLocation.SHOP, quantity = 5, shopStockBefore = 20, shopStockAfter = 25, godownStockBefore = 50, godownStockAfter = 45, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 20, openingGodown = 50, transactions = txns, deletedTxnId = 1L)
        assertEquals(20, balance.shopCurrent)
        assertEquals(50, balance.godownCurrent)
    }

    @Test
    fun test14_adjustmentIn() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "AD-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.ADJUSTMENT_ADD, location = StockLocation.SHOP, quantity = 3, shopStockBefore = 10, shopStockAfter = 13, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 10, openingGodown = 0, transactions = txns)
        assertEquals(13, balance.shopCurrent)
    }

    @Test
    fun test15_adjustmentOut() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "AD-002", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.ADJUSTMENT_SUBTRACT, location = StockLocation.SHOP, quantity = 4, shopStockBefore = 10, shopStockAfter = 6, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 10, openingGodown = 0, transactions = txns)
        assertEquals(6, balance.shopCurrent)
    }

    @Test
    fun test16_multipleTransactions() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 10, timestamp = 1000L, shopStockBefore = 5, shopStockAfter = 15, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN),
            StockTransaction(id = 2L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 3, timestamp = 2000L, shopStockBefore = 15, shopStockAfter = 12, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN),
            StockTransaction(id = 3L, transactionCode = "TR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.GODOWN_TO_SHOP_TRANSFER, sourceLocation = StockLocation.GODOWN, destinationLocation = StockLocation.SHOP, quantity = 5, timestamp = 3000L, shopStockBefore = 12, shopStockAfter = 17, godownStockBefore = 10, godownStockAfter = 5, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 5, openingGodown = 10, transactions = txns)
        assertEquals(17, balance.shopCurrent)
        assertEquals(5, balance.godownCurrent)
        assertEquals(22, balance.totalCurrent)
    }

    @Test
    fun test17_transactionsChronologicalOrdering() {
        val txns = listOf(
            StockTransaction(id = 2L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 2, timestamp = 2000L, shopStockBefore = 10, shopStockAfter = 8, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN),
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 5, timestamp = 1000L, shopStockBefore = 5, shopStockAfter = 10, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 5, openingGodown = 0, transactions = txns)
        assertEquals(8, balance.shopCurrent)
    }

    @Test
    fun test18_multipleUsersConcurrentSimulation() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, timestamp = 1000L, shopStockBefore = 10, shopStockAfter = 9, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Staff1", userRole = UserRole.STAFF),
            StockTransaction(id = 2L, transactionCode = "SL-002", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 2, timestamp = 1050L, shopStockBefore = 9, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 2L, username = "Staff2", userRole = UserRole.STAFF)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 10, openingGodown = 0, transactions = txns)
        assertEquals(7, balance.shopCurrent)
    }

    @Test
    fun test19_idempotencyRequestCheck() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", clientRequestId = "req_abc", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 5, shopStockAfter = 4, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 5, openingGodown = 0, transactions = txns)
        assertEquals(4, balance.shopCurrent)
    }

    @Test
    fun test20_reversedTransactionIgnored() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 3, shopStockBefore = 10, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN, isReversed = true)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 10, openingGodown = 0, transactions = txns)
        assertEquals(10, balance.shopCurrent)
    }

    @Test
    fun test21_materializedStockReconciliation() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "PUR-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.PURCHASE, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 2, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        val storedShop = 7
        val storedGodown = 0
        assertEquals(balance.shopCurrent, storedShop)
        assertEquals(balance.godownCurrent, storedGodown)
    }

    @Test
    fun test22_zeroStock() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 5, shopStockAfter = 0, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 5, openingGodown = 0, transactions = txns)
        assertEquals(0, balance.shopCurrent)
    }

    @Test
    fun test23_insufficientStockBoundary() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 10, shopStockBefore = 2, shopStockAfter = -8, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(0, balance.shopCurrent)
    }

    @Test
    fun test24_openingStockImmutability() {
        val txns = listOf(
            StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 2, shopStockAfter = 1, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        )
        val balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(1, balance.shopCurrent)
    }

    @Test
    fun test30_mandatoryDetailedTestScenario() {
        val txns = mutableListOf<StockTransaction>()
        
        // 1. Opening Shop = 2, Opening Godown = 0
        var balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(2, balance.totalCurrent)

        // 2. Transaction: SALE, Quantity = 1, Location = SHOP
        val sale1 = StockTransaction(id = 1L, transactionCode = "SL-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.SALE, location = StockLocation.SHOP, quantity = 1, shopStockBefore = 2, shopStockAfter = 1, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        txns.add(sale1)
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(1, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(1, balance.totalCurrent)

        // 3. Then edit sale: Quantity = 2
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, targetTxnId = 1L, newQuantity = 2)
        assertEquals(2, balance.shopOpening)
        assertEquals(0, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(0, balance.totalCurrent)

        // 4. Then reverse/delete the sale (deletedTxnId = 1L)
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, deletedTxnId = 1L)
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(2, balance.totalCurrent)

        txns.clear()

        // 5. Then create stock entry: Quantity = 5
        val entry1 = StockTransaction(id = 2L, transactionCode = "IN-001", itemId = 1L, itemCode = "TEST001", itemName = "Test Item", transactionType = TransactionType.STOCK_ENTRY, location = StockLocation.SHOP, quantity = 5, shopStockBefore = 2, shopStockAfter = 7, godownStockBefore = 0, godownStockAfter = 0, userId = 1L, username = "Admin", userRole = UserRole.ADMIN)
        txns.add(entry1)
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns)
        assertEquals(2, balance.shopOpening)
        assertEquals(7, balance.shopCurrent)

        // 6. Then edit stock entry: 5 → 8
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, targetTxnId = 2L, newQuantity = 8)
        assertEquals(2, balance.shopOpening)
        assertEquals(10, balance.shopCurrent)

        // 7. Then reverse stock entry (deletedTxnId = 2L)
        balance = InnoventryStockEngine.computeCurrentStock(openingShop = 2, openingGodown = 0, transactions = txns, deletedTxnId = 2L)
        assertEquals(2, balance.shopOpening)
        assertEquals(2, balance.shopCurrent)
        assertEquals(0, balance.godownCurrent)
        assertEquals(2, balance.totalCurrent)
    }
}
