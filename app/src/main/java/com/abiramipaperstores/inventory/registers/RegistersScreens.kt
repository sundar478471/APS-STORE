package com.abiramipaperstores.inventory.registers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.reports.ReportExportHelper
import com.abiramipaperstores.inventory.repository.StockRepository
import com.abiramipaperstores.inventory.ui.components.AppSearchBar
import com.abiramipaperstores.inventory.ui.components.EmptyStateView
import com.abiramipaperstores.inventory.ui.components.StockBadge
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.NavySecondary
import com.abiramipaperstores.inventory.ui.theme.semanticColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterFilterHeader(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    fromDate: Long?,
    toDate: Long?,
    onApplyDateFilter: (Long?, Long?) -> Unit,
    placeholder: String = "Search all details, remarks, codes..."
) {
    var showFromDatePicker by remember { mutableStateOf(false) }
    var showToDatePicker by remember { mutableStateOf(false) }
    var pendingFrom by remember(fromDate) { mutableStateOf(fromDate) }
    var pendingTo by remember(toDate) { mutableStateOf(toDate) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppSearchBar(query = searchQuery, onQueryChange = onSearchChange, placeholder = placeholder)

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("From Date", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { showFromDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        val text = pendingFrom?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it)) } ?: "All Time"
                        Text(text, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text("To Date", style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        onClick = { showToDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        val text = pendingTo?.let { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(it)) } ?: "Present"
                        Text(text, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onApplyDateFilter(pendingFrom, pendingTo) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text("Apply Date Filter", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        pendingFrom = null
                        pendingTo = null
                        onApplyDateFilter(null, null)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    Text("Reset Dates", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    if (showFromDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = pendingFrom ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showFromDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pendingFrom = datePickerState.selectedDateMillis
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

    if (showToDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = pendingTo ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showToDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pendingTo = datePickerState.selectedDateMillis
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
fun TransactionDetailDialog(
    txn: StockTransaction,
    stockRepository: StockRepository,
    currentUser: User?,
    onDismiss: () -> Unit,
    onEditClick: (StockTransaction) -> Unit,
    onDeleteSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (errorMessage != null) {
                        Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Transaction Code: ${txn.transactionCode}")
                    Text("Item Name: ${txn.itemName}")
                    Text("Type: ${txn.transactionType.displayName}")
                    Text("Quantity: ${txn.quantity}")
                    Text("Date & Time: $dateStr")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "This transaction will be permanently removed and the related inventory stock will be recalculated. This action cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.semanticColors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isDeleting = true
                        scope.launch {
                            val user = currentUser ?: User(id = 1L, username = "admin", fullName = "Admin", role = UserRole.ADMIN)
                            val result = stockRepository.deleteTransaction(txn.id, user)
                            isDeleting = false
                            result.onSuccess {
                                showDeleteConfirm = false
                                onDeleteSuccess()
                                onDismiss()
                            }.onFailure { ex ->
                                errorMessage = ex.localizedMessage ?: "Failed to delete transaction."
                            }
                        }
                    },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                    } else {
                        Text("DELETE")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Transaction Details", fontWeight = FontWeight.Bold)
                Text(txn.transactionCode, style = MaterialTheme.typography.labelMedium, color = NavyPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DetailRow("Date & Time", dateStr)
                DetailRow("Item Code", txn.itemCode)
                DetailRow("Item Name", txn.itemName)
                DetailRow("Type", txn.transactionType.displayName)
                txn.saleType?.let { DetailRow("Sale Type", it.displayName) }
                txn.location?.let { DetailRow("Location", it.name) }
                txn.sourceLocation?.let { DetailRow("Source", it.name) }
                txn.destinationLocation?.let { DetailRow("Destination", it.name) }
                DetailRow("Quantity", txn.quantity.toString())
                DetailRow("Shop Stock", "${txn.shopStockBefore} ➔ ${txn.shopStockAfter}")
                DetailRow("Godown Stock", "${txn.godownStockBefore} ➔ ${txn.godownStockAfter}")
                DetailRow("User", "${txn.username} (${txn.userRole})")
                if (txn.remarks.isNotBlank()) DetailRow("Remarks", txn.remarks)
                if (!txn.referenceId.isNullOrBlank()) DetailRow("Reference ID", txn.referenceId)
                DetailRow("Client Request ID", txn.clientRequestId)
                DetailRow("Status", if (txn.isReversed) "REVERSED" else "COMPLETED")
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (currentUser?.hasPermission(Permission.REVERSE_TRANSACTION) == true || currentUser?.role == UserRole.ADMIN) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
                if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                    Button(
                        onClick = { onEditClick(txn) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EditTransactionDialog(
    txn: StockTransaction,
    stockRepository: StockRepository,
    currentUser: User?,
    onDismiss: () -> Unit,
    onSaveSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var quantityText by remember { mutableStateOf(txn.quantity.toString()) }
    var remarksText by remember { mutableStateOf(txn.remarks) }
    var referenceIdText by remember { mutableStateOf(txn.referenceId.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaction (${txn.transactionCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorMessage != null) {
                    Text(errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text("Quantity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = remarksText,
                    onValueChange = { remarksText = it },
                    label = { Text("Remarks / Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = referenceIdText,
                    onValueChange = { referenceIdText = it },
                    label = { Text("Reference ID (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = quantityText.toIntOrNull()
                    if (qty == null || qty <= 0) {
                        errorMessage = "Please enter a valid positive quantity."
                        return@Button
                    }
                    if (currentUser == null) {
                        errorMessage = "No active user session."
                        return@Button
                    }
                    isLoading = true
                    scope.launch {
                        val result = stockRepository.updateTransaction(
                            targetTxnId = txn.id,
                            newQuantity = qty,
                            newRemarks = remarksText,
                            newReferenceId = referenceIdText.ifBlank { null },
                            user = currentUser
                        )
                        isLoading = false
                        result.onSuccess {
                            onSaveSuccess()
                            onDismiss()
                        }.onFailure { ex ->
                            errorMessage = ex.localizedMessage ?: "Failed to update transaction."
                        }
                    }
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                } else {
                    Text("Update & Sync D1")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

fun matchItemSearch(item: PaperItem, query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    val createdStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(item.createdAt)).lowercase()

    return item.name.lowercase().contains(q) ||
            item.code.lowercase().contains(q) ||
            item.categoryName.lowercase().contains(q) ||
            item.brandName.lowercase().contains(q) ||
            item.unitSymbol.lowercase().contains(q) ||
            item.gsm.toString().contains(q) ||
            item.size.lowercase().contains(q) ||
            item.shopStock.toString().contains(q) ||
            item.godownStock.toString().contains(q) ||
            item.totalStock.toString().contains(q) ||
            item.minimumStock.toString().contains(q) ||
            item.stockStatus.displayName.lowercase().contains(q) ||
            createdStr.contains(q)
}

fun matchTransactionSearch(t: StockTransaction, query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(t.timestamp)).lowercase()

    return t.itemName.lowercase().contains(q) ||
            t.itemCode.lowercase().contains(q) ||
            t.transactionCode.lowercase().contains(q) ||
            t.clientRequestId.lowercase().contains(q) ||
            (t.referenceId?.lowercase()?.contains(q) == true) ||
            t.username.lowercase().contains(q) ||
            t.userRole.name.lowercase().contains(q) ||
            t.remarks.lowercase().contains(q) ||
            t.quantity.toString().contains(q) ||
            t.shopStockBefore.toString().contains(q) ||
            t.shopStockAfter.toString().contains(q) ||
            t.godownStockBefore.toString().contains(q) ||
            t.godownStockAfter.toString().contains(q) ||
            t.transactionType.displayName.lowercase().contains(q) ||
            (t.saleType?.displayName?.lowercase()?.contains(q) == true) ||
            (t.location?.name?.lowercase()?.contains(q) == true) ||
            (t.sourceLocation?.name?.lowercase()?.contains(q) == true) ||
            (t.destinationLocation?.name?.lowercase()?.contains(q) == true) ||
            dateStr.contains(q) ||
            (if (t.isReversed) "reversed" else "completed").contains(q)
}

fun matchDateRange(timestamp: Long, from: Long?, to: Long?): Boolean {
    val cal = Calendar.getInstance()
    val start = from?.let {
        cal.timeInMillis = it
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.timeInMillis
    } ?: 0L

    val end = to?.let {
        cal.timeInMillis = it
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        cal.timeInMillis
    } ?: Long.MAX_VALUE

    return timestamp in start..end
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TotalRegisterScreen(
    items: List<PaperItem>,
    @Suppress("UNUSED_PARAMETER") stockRepository: StockRepository,
    @Suppress("UNUSED_PARAMETER") currentUser: User?,
    onNavigateToItemDetail: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    val filtered = remember(items, searchQuery, fromDate, toDate) {
        items.filter { item ->
            matchDateRange(item.createdAt, fromDate, toDate) && matchItemSearch(item, searchQuery)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Total Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockCsv(context, filtered, "Total Register")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockPdf(context, filtered, "Total Register")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search items, codes, remarks, categories..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No paper inventory records found matching criteria.", icon = Icons.Default.Inventory2)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToItemDetail(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(item.name, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(item.code, color = NavySecondary, style = MaterialTheme.typography.labelMedium)
                                        IconButton(onClick = { onNavigateToItemDetail(item.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Item", modifier = Modifier.size(18.dp), tint = NavyPrimary)
                                        }
                                    }
                                }
                                Text("Category: ${item.categoryName} • Brand: ${item.brandName.ifBlank { "Generic" }}", style = MaterialTheme.typography.bodySmall)
                                StockBadge(shopStock = item.shopStock, godownStock = item.godownStock, unitSymbol = item.unitSymbol, reorderLevel = item.minimumStock)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaleRegisterScreen(
    transactions: List<StockTransaction>,
    stockRepository: StockRepository,
    currentUser: User?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    val sales = remember(transactions) { transactions.filter { it.transactionType == TransactionType.SALE } }
    val filtered = remember(sales, searchQuery, fromDate, toDate, refreshTrigger) {
        sales.filter { txn ->
            matchDateRange(txn.timestamp, fromDate, toDate) && matchTransactionSearch(txn, searchQuery)
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sale Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionCsv(context, filtered, "Sale Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionPdf(context, filtered, "Sale Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search sales by item, remarks, txn code..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No sale transactions found matching criteria.", icon = Icons.Default.PointOfSale)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { txn ->
                        val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(txn.transactionCode, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = NavyPrimary)
                                        IconButton(onClick = { selectedViewTxn = txn }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                        }
                                        if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                                            IconButton(onClick = { selectedEditTxn = txn }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Transaction", modifier = Modifier.size(16.dp), tint = NavySecondary)
                                            }
                                        }
                                    }
                                }
                                Text(txn.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Sale Type: ${txn.saleType?.displayName ?: "Normal"} • Location: ${txn.location ?: "Shop"} • Qty: ${txn.quantity}", style = MaterialTheme.typography.bodySmall)
                                if (txn.remarks.isNotBlank()) {
                                    Text("Remarks: ${txn.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReturnRegisterScreen(
    transactions: List<StockTransaction>,
    stockRepository: StockRepository,
    currentUser: User?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    val returns = remember(transactions) { transactions.filter { it.transactionType == TransactionType.RETURN } }
    val filtered = remember(returns, searchQuery, fromDate, toDate, refreshTrigger) {
        returns.filter { txn ->
            matchDateRange(txn.timestamp, fromDate, toDate) && matchTransactionSearch(txn, searchQuery)
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Return Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionCsv(context, filtered, "Return Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionPdf(context, filtered, "Return Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search returns, remarks, items..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No return transactions found matching criteria.", icon = Icons.AutoMirrored.Filled.AssignmentReturn)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { txn ->
                        val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(txn.transactionCode, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { selectedViewTxn = txn }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                        }
                                        if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                                            IconButton(onClick = { selectedEditTxn = txn }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Transaction", modifier = Modifier.size(16.dp), tint = NavySecondary)
                                            }
                                        }
                                    }
                                }
                                Text(txn.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Return Qty: ${txn.quantity} • Location: ${txn.location ?: "Shop"}", style = MaterialTheme.typography.bodySmall)
                                if (txn.remarks.isNotBlank()) {
                                    Text("Reason/Details: ${txn.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferRegisterScreen(
    transactions: List<StockTransaction>,
    stockRepository: StockRepository,
    currentUser: User?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    val transfers = remember(transactions) { transactions.filter { it.transactionType == TransactionType.GODOWN_TO_SHOP_TRANSFER } }
    val filtered = remember(transfers, searchQuery, fromDate, toDate, refreshTrigger) {
        transfers.filter { txn ->
            matchDateRange(txn.timestamp, fromDate, toDate) && matchTransactionSearch(txn, searchQuery)
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transfer Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionCsv(context, filtered, "Transfer Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionPdf(context, filtered, "Transfer Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search transfers, remarks, items..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No transfer records found matching criteria.", icon = Icons.AutoMirrored.Filled.CompareArrows)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { txn ->
                        val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(txn.transactionCode, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { selectedViewTxn = txn }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                        }
                                        if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                                            IconButton(onClick = { selectedEditTxn = txn }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Transaction", modifier = Modifier.size(16.dp), tint = NavySecondary)
                                            }
                                        }
                                    }
                                }
                                Text(txn.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Source: ${txn.sourceLocation ?: StockLocation.GODOWN} ➔ Destination: ${txn.destinationLocation ?: StockLocation.SHOP}", style = MaterialTheme.typography.bodySmall)
                                Text("Quantity Transferred: ${txn.quantity}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
                                if (txn.remarks.isNotBlank()) {
                                    Text("Remarks: ${txn.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockRegisterScreen(
    transactions: List<StockTransaction>,
    stockRepository: StockRepository,
    currentUser: User?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    val filtered = remember(transactions, searchQuery, fromDate, toDate, refreshTrigger) {
        transactions.filter { txn ->
            matchDateRange(txn.timestamp, fromDate, toDate) && matchTransactionSearch(txn, searchQuery)
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Stock Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionCsv(context, filtered, "Stock Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionPdf(context, filtered, "Stock Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search stock history, remarks, txn type..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No stock movement records found matching criteria.", icon = Icons.AutoMirrored.Filled.ReceiptLong)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { txn ->
                        val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))
                        val stockBefore = if (txn.location == StockLocation.SHOP) txn.shopStockBefore else txn.godownStockBefore
                        val stockAfter = if (txn.location == StockLocation.SHOP) txn.shopStockAfter else txn.godownStockAfter
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(txn.transactionCode, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { selectedViewTxn = txn }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                        }
                                        if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                                            IconButton(onClick = { selectedEditTxn = txn }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Transaction", modifier = Modifier.size(16.dp), tint = NavySecondary)
                                            }
                                        }
                                    }
                                }
                                Text(txn.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Type: ${txn.transactionType.displayName} • Qty: ${txn.quantity}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text("Stock: $stockBefore ➔ $stockAfter", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                if (txn.remarks.isNotBlank()) {
                                    Text("Remarks: ${txn.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdjustmentRegisterScreen(
    transactions: List<StockTransaction>,
    stockRepository: StockRepository,
    currentUser: User?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    var selectedViewTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var selectedEditTxn by remember { mutableStateOf<StockTransaction?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }

    val adjustments = remember(transactions) {
        transactions.filter {
            it.transactionType == TransactionType.ADJUSTMENT_ADD || it.transactionType == TransactionType.ADJUSTMENT_SUBTRACT
        }
    }
    val filtered = remember(adjustments, searchQuery, fromDate, toDate, refreshTrigger) {
        adjustments.filter { txn ->
            matchDateRange(txn.timestamp, fromDate, toDate) && matchTransactionSearch(txn, searchQuery)
        }
    }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Adjustment Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionCsv(context, filtered, "Adjustment Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateTransactionPdf(context, filtered, "Adjustment Register", "All Time")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search adjustments, reasons, item names..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No stock adjustment records found matching criteria.", icon = Icons.Default.Tune)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { txn ->
                        val dateStr = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault()).format(Date(txn.timestamp))
                        val stockBefore = if (txn.location == StockLocation.SHOP) txn.shopStockBefore else txn.godownStockBefore
                        val stockAfter = if (txn.location == StockLocation.SHOP) txn.shopStockAfter else txn.godownStockAfter
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.textSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(txn.transactionCode, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { selectedViewTxn = txn }, modifier = Modifier.size(30.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Transaction", modifier = Modifier.size(16.dp), tint = NavyPrimary)
                                        }
                                        if (currentUser?.hasPermission(Permission.VIEW_STOCK_LEDGER) == true) {
                                            IconButton(onClick = { selectedEditTxn = txn }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Transaction", modifier = Modifier.size(16.dp), tint = NavySecondary)
                                            }
                                        }
                                    }
                                }
                                Text(txn.itemName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Adjustment Type: ${txn.transactionType.displayName} • Qty Changed: ${txn.quantity}", style = MaterialTheme.typography.bodySmall)
                                Text("Previous Qty: $stockBefore ➔ New Qty: $stockAfter", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                if (txn.remarks.isNotBlank()) {
                                    Text("Reason: ${txn.remarks}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LowStockScreen(
    items: List<PaperItem>,
    @Suppress("UNUSED_PARAMETER") stockRepository: StockRepository,
    @Suppress("UNUSED_PARAMETER") currentUser: User?,
    onNavigateToItemDetail: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    val lowStockItems = remember(items) { items.filter { it.isLowStock || it.isOutOfStock } }
    val filtered = remember(lowStockItems, searchQuery, fromDate, toDate) {
        lowStockItems.filter { item ->
            matchDateRange(item.createdAt, fromDate, toDate) && matchItemSearch(item, searchQuery)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Low Stock Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockCsv(context, filtered, "Low Stock")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockPdf(context, filtered, "Low Stock")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search low stock items..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "All items are well above reorder levels matching criteria.", icon = Icons.Default.Warning)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToItemDetail(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(item.name, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Min Reorder: ${item.minimumStock} ${item.unitSymbol}", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onNavigateToItemDetail(item.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Item", modifier = Modifier.size(18.dp), tint = NavyPrimary)
                                        }
                                    }
                                }
                                Text("Code: ${item.code} • Category: ${item.categoryName}", style = MaterialTheme.typography.bodySmall)
                                StockBadge(shopStock = item.shopStock, godownStock = item.godownStock, unitSymbol = item.unitSymbol, reorderLevel = item.minimumStock)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopStockScreen(
    items: List<PaperItem>,
    @Suppress("UNUSED_PARAMETER") stockRepository: StockRepository,
    @Suppress("UNUSED_PARAMETER") currentUser: User?,
    onNavigateToItemDetail: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    val shopItems = remember(items) { items.filter { it.shopStock > 0 } }
    val filtered = remember(shopItems, searchQuery, fromDate, toDate) {
        shopItems.filter { item ->
            matchDateRange(item.createdAt, fromDate, toDate) && matchItemSearch(item, searchQuery)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Shop Stock Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockCsv(context, filtered, "Shop Stock")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockPdf(context, filtered, "Shop Stock")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search shop stock items..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No items found in shop stock matching criteria.", icon = Icons.Default.Store)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToItemDetail(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(item.name, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Shop Stock: ${item.shopStock} ${item.unitSymbol}", color = NavyPrimary, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onNavigateToItemDetail(item.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Item", modifier = Modifier.size(18.dp), tint = NavyPrimary)
                                        }
                                    }
                                }
                                Text("Code: ${item.code} • Category: ${item.categoryName} • Brand: ${item.brandName.ifBlank { "Generic" }}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GodownStockScreen(
    items: List<PaperItem>,
    @Suppress("UNUSED_PARAMETER") stockRepository: StockRepository,
    @Suppress("UNUSED_PARAMETER") currentUser: User?,
    onNavigateToItemDetail: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf<Long?>(null) }
    var toDate by remember { mutableStateOf<Long?>(null) }

    val godownItems = remember(items) { items.filter { it.godownStock > 0 } }
    val filtered = remember(godownItems, searchQuery, fromDate, toDate) {
        godownItems.filter { item ->
            matchDateRange(item.createdAt, fromDate, toDate) && matchItemSearch(item, searchQuery)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Godown Stock Register", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockCsv(context, filtered, "Godown Stock")
                        ReportExportHelper.shareFile(context, file, "text/csv")
                    }) { Icon(Icons.Default.Download, contentDescription = "Export CSV") }
                    IconButton(onClick = {
                        val file = ReportExportHelper.generateStockPdf(context, filtered, "Godown Stock")
                        ReportExportHelper.shareFile(context, file, "application/pdf")
                    }) { Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RegisterFilterHeader(
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                fromDate = fromDate,
                toDate = toDate,
                onApplyDateFilter = { f, t -> fromDate = f; toDate = t },
                placeholder = "Search godown stock items..."
            )

            if (filtered.isEmpty()) {
                EmptyStateView(message = "No items found in godown stock matching criteria.", icon = Icons.Default.Warehouse)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(filtered) { item ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onNavigateToItemDetail(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Text(item.name, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("Godown Stock: ${item.godownStock} ${item.unitSymbol}", color = NavyPrimary, fontWeight = FontWeight.Bold)
                                        IconButton(onClick = { onNavigateToItemDetail(item.id) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Visibility, contentDescription = "View Item", modifier = Modifier.size(18.dp), tint = NavyPrimary)
                                        }
                                    }
                                }
                                Text("Code: ${item.code} • Category: ${item.categoryName} • Brand: ${item.brandName.ifBlank { "Generic" }}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
