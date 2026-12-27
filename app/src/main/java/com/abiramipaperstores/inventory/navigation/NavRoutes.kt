package com.abiramipaperstores.inventory.navigation

sealed class NavRoute(val route: String) {
    data object Splash : NavRoute("splash")
    data object Login : NavRoute("login")
    @Suppress("unused")
    data object Register : NavRoute("register")
    data object ForgotPassword : NavRoute("forgot_password")
    data object Dashboard : NavRoute("dashboard")
    data object InventoryList : NavRoute("inventory_list")
    data object AddItem : NavRoute("add_item")
    data object EditItem : NavRoute("edit_item/{itemId}") {
        fun createRoute(itemId: Long) = "edit_item/$itemId"
    }
    data object ItemDetail : NavRoute("item_detail/{itemId}") {
        fun createRoute(itemId: Long) = "item_detail/$itemId"
    }
    data object OpeningStock : NavRoute("opening_stock/{itemId}") {
        fun createRoute(itemId: Long) = "opening_stock/$itemId"
    }
    data object CategoriesAndBrands : NavRoute("categories_brands")

    // Transactions
    data object RecordSale : NavRoute("record_sale?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "record_sale?itemId=$itemId" else "record_sale"
    }
    data object RecordReturn : NavRoute("record_return?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "record_return?itemId=$itemId" else "record_return"
    }
    data object TransferStock : NavRoute("transfer_stock?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "transfer_stock?itemId=$itemId" else "transfer_stock"
    }
    data object StockEntry : NavRoute("stock_entry?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "stock_entry?itemId=$itemId" else "stock_entry"
    }
    data object StockAdjustment : NavRoute("stock_adjustment?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "stock_adjustment?itemId=$itemId" else "stock_adjustment"
    }
    data object TransactionHistory : NavRoute("transaction_history?itemId={itemId}") {
        fun createRoute(itemId: Long? = null) = if (itemId != null) "transaction_history?itemId=$itemId" else "transaction_history"
    }
    data object TransactionDetail : NavRoute("transaction_detail/{txnId}") {
        fun createRoute(txnId: Long) = "transaction_detail/$txnId"
    }

    // Reports, Staff Management & Settings
    data object Reports : NavRoute("reports")
    data object StaffManagement : NavRoute("staff_management")
    data object Settings : NavRoute("settings")
    data object SharedBoard : NavRoute("shared_board")

    // Registers
    data object TotalRegister : NavRoute("total_register")
    data object SaleRegister : NavRoute("sale_register")
    data object ReturnRegister : NavRoute("return_register")
    data object TransferRegister : NavRoute("transfer_register")
    data object StockRegister : NavRoute("stock_register")
    data object AdjustmentRegister : NavRoute("adjustment_register")
    data object LowStock : NavRoute("low_stock")
    data object ShopStock : NavRoute("shop_stock")
    data object GodownStock : NavRoute("godown_stock")
}
