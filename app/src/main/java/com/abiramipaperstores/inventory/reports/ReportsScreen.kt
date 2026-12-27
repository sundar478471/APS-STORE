package com.abiramipaperstores.inventory.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.registers.TransactionDetailDialog
import com.abiramipaperstores.inventory.registers.EditTransactionDialog
import com.abiramipaperstores.inventory.repository.StockRepository
import com.abiramipaperstores.inventory.ui.components.AppSearchBar
import com.abiramipaperstores.inventory.ui.components.EmptyStateView
import com.abiramipaperstores.inventory.ui.components.StatCard
import com.abiramipaperstores.inventory.ui.components.StockBadge
import com.abiramipaperstores.inventory.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    stockRepository: StockRepository,
    currentUser: User?,
    onNavigateToTransactionDetail: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val filterParams by viewModel.filterParams.collectAsState()
    val summaryStats by viewModel.summaryStats.collectAsState()
    val filteredItems by viewModel.filteredItems.collectAsState()
    val filteredTxns by viewModel.filteredTransactions.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    if (selectedViewTxn != null) {
        TransactionDetailDialog(
            txn = selectedViewTxn!!,
            stockRepository = stockRepository,
            currentUser = currentUser,
            onDismiss = { selectedViewTxn = null },
            onEditClick = { txn ->
                selectedViewTxn = null
                selectedEditTxn = txn
            },
            onDeleteSuccess = { refreshTrigger++ }
        )
    }

    if (selectedEditTxn != null) {
        EditTransactionDialog(
            txn = selectedEditTxn!!,
            stockRepository = stockRepository,
            currentUser = currentUser,
            onDismiss = { selectedEditTxn = null },
            onSaveSuccess = { refreshTrigger++ }
        )
    }

    val isAdmin = currentUser?.hasPermission(Permission.MANAGE_ITEMS) == true

    var showFromDatePicker by remember { mutableStateOf(false) }
    var showToDatePicker by remember { mutableStateOf(false) }

    var pendingFromDate by remember(filterParams.customFromDate) { mutableStateOf(filterParams.customFromDate) }
    var pendingToDate by remember(filterParams.customToDate) { mutableStateOf(filterParams.customToDate) }

    val isItemListReport = (filterParams.category == ReportCategory.STOCK_REPORT) ||
            (filterParams.category == ReportCategory.LOW_STOCK_REPORT) ||
            (filterParams.category == ReportCategory.SHOP_STOCK_REPORT) ||
            (filterParams.category == ReportCategory.GODOWN_STOCK_REPORT)

    val categoriesList = remember(isAdmin) {
        listOf(
            ReportCategory.STOCK_REPORT,
            ReportCategory.MOVEMENT_REPORT,
            ReportCategory.SALES_REPORT,
            ReportCategory.STOCK_IN_REPORT,
            ReportCategory.ITEM_WISE_REPORT,
            ReportCategory.LOW_STOCK_REPORT,
            ReportCategory.SHOP_STOCK_REPORT,
            ReportCategory.GODOWN_STOCK_REPORT,
            ReportCategory.TOTAL_REGISTER_ALL,
            ReportCategory.SALE_REGISTER,
            ReportCategory.RETURN_REGISTER,
            ReportCategory.TRANSFER_REGISTER,
            ReportCategory.ADJUSTMENT_REGISTER
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header & Export Actions Bar
        item {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Reports & Analytics",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Real-time stock ledger analytics and exports",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.outline)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.exportCsv(context) },
                        enabled = errorMessage == null,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("CSV", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = { viewModel.exportPdf(context) },
                        enabled = errorMessage == null,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // 11 Report Categories Carousel
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(categoriesList) { cat ->
                    FilterChip(
                        selected = filterParams.category == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat.displayName) }
                    )
                }
            }
        }

        // Fast Search Bar
        item {
            AppSearchBar(
                query = filterParams.searchQuery,
                onQueryChange = { viewModel.onSearchQueryChange(it) },
                placeholder = "Search item, code, category, remarks, txn code..."
            )
        }

        // Date Range Filters
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Date Range Filter (Optional)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NavyPrimary))
                    
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("From Date", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { showFromDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                val text = pendingFromDate?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it)) } ?: "Select Date"
                                Text(text, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.weight(1f))
                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        
                        Column(modifier = Modifier.weight(1f)) {
                            Text("To Date", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(
                                onClick = { showToDatePicker = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                val text = pendingToDate?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it)) } ?: "Select Date"
                                Text(text, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.weight(1f))
                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { viewModel.setCustomDateRange(pendingFromDate, pendingToDate) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                        ) {
                            Text("Apply Filter")
                        }
                        
                        OutlinedButton(
                            onClick = { 
                                pendingFromDate = null
                                pendingToDate = null
                                viewModel.selectDateFilter(ReportDateFilter.ALL_TIME) 
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Clear / Reset")
                        }
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        // Location Filter Chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterParams.selectedLocation == null,
                    onClick = { viewModel.selectLocationFilter(null) },
                    label = { Text("All Locations") }
                )
                StockLocation.entries.forEach { loc ->
                    FilterChip(
                        selected = filterParams.selectedLocation == loc,
                        onClick = { viewModel.selectLocationFilter(loc) },
                        label = { Text(loc.name) }
                    )
                }
            }
        }

        // Transaction Type Filter (if viewing transaction registers)
        if (!isItemListReport) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Filter by Transaction Type", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NavyPrimary))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = filterParams.selectedTransactionType == null,
                                onClick = { viewModel.selectTransactionTypeFilter(null) },
                                label = { Text("All Types") }
                            )
                        }
                        items(TransactionType.entries) { type ->
                            FilterChip(
                                selected = filterParams.selectedTransactionType == type,
                                onClick = { viewModel.selectTransactionTypeFilter(type) },
                                label = { Text(type.displayName) }
                            )
                        }
                    }
                }
            }
        }

        // KPI Summary Header Grid
        item {
            EnhancedReportSummaryHeaderGrid(
                category = filterParams.category,
                stats = summaryStats
            )
        }

        // Section Title
        item {
            Text(
                text = "${filterParams.category.displayName} Records (${if (isItemListReport) filteredItems.size else filteredTxns.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = NavyPrimary)
            )
        }

        // Main Report Data List
        if (isItemListReport) {
            if (filteredItems.isEmpty()) {
                item { EmptyStateView(message = "No paper items found matching active filters.", icon = Icons.Default.Inventory2) }
            } else {
                items(filteredItems) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(item.name, fontWeight = FontWeight.Bold)
                                Text(item.code, color = NavySecondary, style = MaterialTheme.typography.labelMedium)
                            }
                            Text("Category: ${item.categoryName} • Brand: ${item.brandName.ifBlank { "Generic" }}", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            StockBadge(
                                shopStock = item.shopStock,
                                godownStock = item.godownStock,
                                unitSymbol = item.unitSymbol,
                                reorderLevel = item.minimumStock
                            )
                        }
                    }
                }
            }
        } else {
            if (filteredTxns.isEmpty()) {
                item { EmptyStateView(message = "No transaction records found for selected filters.", icon = Icons.AutoMirrored.Filled.ReceiptLong) }
            } else {
                items(filteredTxns) { txn ->
                    EnhancedReportLedgerRowCard(
                        txn = txn,
                        onViewClick = { selectedViewTxn = txn },
                        onClick = { onNavigateToTransactionDetail(txn.id) }
                    )
                }
            }
        }
    }

    // From Date Picker
    if (showFromDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = pendingFromDate ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showFromDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pendingFromDate = datePickerState.selectedDateMillis
                    showFromDatePicker = false
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showFromDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // To Date Picker
    if (showToDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = pendingToDate ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showToDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pendingToDate = datePickerState.selectedDateMillis
                    showToDatePicker = false
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showToDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
fun EnhancedReportSummaryHeaderGrid(
    category: ReportCategory,
    stats: EnhancedReportSummaryStats
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Summary Metrics",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NavyPrimary)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    title = "Total Value / Count",
                    value = String.format(Locale.getDefault(), "%,d", stats.totalTransactions),
                    subtitle = if (category == ReportCategory.STOCK_REPORT) "Total Items" else "Transactions Count",
                    icon = Icons.Default.Assessment,
                    containerColor = NavyPrimary.copy(alpha = 0.08f),
                    contentColor = NavyPrimary,
                    modifier = Modifier.weight(1f)
                )

                StatCard(
                    title = "Total Quantity Moved",
                    value = String.format(Locale.getDefault(), "%,d", stats.totalQuantitySold),
                    subtitle = "Units Sold/Dispatched",
                    icon = Icons.Default.ArrowUpward,
                    containerColor = LowStockRed.copy(alpha = 0.12f),
                    contentColor = LowStockRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun EnhancedReportLedgerRowCard(
    txn: StockTransaction,
    onViewClick: () -> Unit,
    onClick: () -> Unit
) {
    val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
    val dateStr = sdf.format(Date(txn.timestamp))

    val isStockIn = txn.transactionType == TransactionType.STOCK_ENTRY ||
            txn.transactionType == TransactionType.RETURN ||
            txn.transactionType == TransactionType.ADJUSTMENT_ADD ||
            txn.transactionType == TransactionType.OPENING_STOCK

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
        shape = RoundedCornerShape(10.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // First item: Date & Time as FIRST column / leading element
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = dateStr,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.semanticColors.textSecondary
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = if (isStockIn) MaterialTheme.semanticColors.success.copy(alpha = 0.15f) else MaterialTheme.semanticColors.error.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (isStockIn) "STOCK IN (+)" else "STOCK OUT (-)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isStockIn) MaterialTheme.semanticColors.success else MaterialTheme.semanticColors.error,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    IconButton(onClick = onViewClick, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(txn.itemName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary))
                    Text(
                        text = "${txn.transactionType.displayName}${txn.saleType?.let { " (${it.displayName})" } ?: ""}${txn.location?.let { " • $it" } ?: ""}",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    )
                }

                Text(
                    text = "${if (isStockIn) "+" else "-"}${txn.quantity} units",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (isStockIn) MaterialTheme.semanticColors.success else MaterialTheme.semanticColors.error
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val stockBefore = if (txn.location == StockLocation.SHOP) txn.shopStockBefore else txn.godownStockBefore
                val stockAfter = if (txn.location == StockLocation.SHOP) txn.shopStockAfter else txn.godownStockAfter
                Text(
                    text = "Stock: $stockBefore ➔ $stockAfter",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary)
                )
                Text(
                    text = txn.transactionCode,
                    style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.semanticColors.textSecondary, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
