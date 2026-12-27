package com.abiramipaperstores.inventory.transactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.*
import com.abiramipaperstores.inventory.ui.components.AppSearchBar
import com.abiramipaperstores.inventory.ui.components.EmptyStateView
import com.abiramipaperstores.inventory.ui.theme.LowStockRed
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.NavySecondary
import com.abiramipaperstores.inventory.ui.theme.semanticColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionHistoryScreen(
    viewModel: TransactionViewModel,
    preSelectedItemId: Long? = null,
    onNavigateBack: () -> Unit,
    onNavigateToDetail: (Long) -> Unit,
) {
    val allTxns by viewModel.allTransactions.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val isAdmin = (viewModel.currentUser?.role == UserRole.ADMIN)

    val searchQuery by viewModel.searchQuery.collectAsState()
    var selectedTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var selectedDateRange by remember { mutableStateOf(DateRangeFilter.ALL) }
    var selectedLocationFilter by remember { mutableStateOf<StockLocation?>(null) }

    var txnToReverse by remember { mutableStateOf<StockTransaction?>(null) }
    var reversalReason by remember { mutableStateOf("") }
    var txnForMovementDetails by remember { mutableStateOf<StockTransaction?>(null) }

    val filteredTxns = remember(allTxns, searchQuery, selectedTypeFilter, selectedDateRange, selectedLocationFilter, preSelectedItemId) {
        val now = System.currentTimeMillis()
        val dateThreshold = when (selectedDateRange) {
            DateRangeFilter.ALL -> 0L
            DateRangeFilter.TODAY -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            DateRangeFilter.LAST_7_DAYS -> now - (7L * 24 * 60 * 60 * 1000)
            DateRangeFilter.LAST_30_DAYS -> now - (30L * 24 * 60 * 60 * 1000)
        }

        allTxns.filter { txn ->
            if (txn.isReversed || txn.transactionType == TransactionType.REVERSAL) return@filter false
            val matchesItem = preSelectedItemId == null || txn.itemId == preSelectedItemId
            val matchesQuery = searchQuery.isBlank() ||
                    txn.itemName.contains(searchQuery, ignoreCase = true) ||
                    txn.itemCode.contains(searchQuery, ignoreCase = true) ||
                    txn.transactionCode.contains(searchQuery, ignoreCase = true) ||
                    (txn.referenceId != null && txn.referenceId.contains(searchQuery, ignoreCase = true)) ||
                    txn.username.contains(searchQuery, ignoreCase = true)

            val matchesType = selectedTypeFilter == null || txn.transactionType == selectedTypeFilter
            val matchesDate = txn.timestamp >= dateThreshold
            val matchesLocation = selectedLocationFilter == null ||
                    txn.location == selectedLocationFilter ||
                    txn.sourceLocation == selectedLocationFilter ||
                    txn.destinationLocation == selectedLocationFilter

            matchesItem && matchesQuery && matchesType && matchesDate && matchesLocation
        }.sortedByDescending { it.timestamp }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (preSelectedItemId != null) "Item Stock Ledger History" else "Stock Ledger History", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            AppSearchBar(
                query = searchQuery,
                onQueryChange = { viewModel.setSearchQuery(it) },
                placeholder = "Search txn code, ref ID, item name, user..."
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Date Range Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(DateRangeFilter.entries.toTypedArray()) { range ->
                    FilterChip(
                        selected = selectedDateRange == range,
                        onClick = { selectedDateRange = range },
                        label = { Text(range.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Transaction Type Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text("All Types") }
                    )
                }
                items(TransactionType.entries.toTypedArray()) { type ->
                    FilterChip(
                        selected = selectedTypeFilter == type,
                        onClick = {
                            selectedTypeFilter = if (selectedTypeFilter == type) null else type
                        },
                        label = { Text(type.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Location Filter Chips (ALL, SHOP, GODOWN)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedLocationFilter == null,
                        onClick = { selectedLocationFilter = null },
                        label = { Text("All Locations") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedLocationFilter == StockLocation.SHOP,
                        onClick = { selectedLocationFilter = if (selectedLocationFilter == StockLocation.SHOP) null else StockLocation.SHOP },
                        label = { Text("SHOP") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedLocationFilter == StockLocation.GODOWN,
                        onClick = { selectedLocationFilter = if (selectedLocationFilter == StockLocation.GODOWN) null else StockLocation.GODOWN },
                        label = { Text("GODOWN") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (filteredTxns.isEmpty()) {
                EmptyStateView(
                    message = "No stock ledger records found for selected filters.",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredTxns, key = { it.id }) { txn ->
                        TransactionRowCard(
                            txn = txn,
                            isAdmin = isAdmin,
                            onCardClick = { onNavigateToDetail(txn.id) },
                            onViewDetailsClick = { txnForMovementDetails = txn },
                            onReverseClick = {
                                txnToReverse = txn
                                reversalReason = ""
                            }
                        )
                    }
                }
            }
        }
    }

    // Stock Movement Details Dialog (Eye Icon Action)
    if (txnForMovementDetails != null) {
        StockMovementDetailsDialog(
            txn = txnForMovementDetails!!,
            onDismiss = { txnForMovementDetails = null }
        )
    }

    // Admin Reversal Confirmation Dialog
    if (txnToReverse != null) {
        AlertDialog(
            onDismissRequest = { txnToReverse = null },
            title = { Text("Reverse Transaction", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Are you sure you want to reverse ${txnToReverse?.transactionCode} (${txnToReverse?.itemName})?\n" +
                                "This will undo the stock changes made in this transaction."
                    )
                    OutlinedTextField(
                        value = reversalReason,
                        onValueChange = { reversalReason = it },
                        label = { Text("Reversal Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = txnToReverse ?: return@Button
                        viewModel.reverseTransaction(
                            targetTxnId = target.id,
                            reason = reversalReason
                        ) {
                            txnToReverse = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LowStockRed),
                    enabled = reversalReason.isNotBlank()
                ) {
                    Text("Confirm Reversal")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { txnToReverse = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TransactionRowCard(
    txn: StockTransaction,
    isAdmin: Boolean,
    onCardClick: () -> Unit,
    onViewDetailsClick: () -> Unit,
    onReverseClick: () -> Unit
) {
    val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
    val dateStr = sdf.format(Date(txn.timestamp))

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (txn.isReversed) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else MaterialTheme.semanticColors.surface
        ),
        shape = RoundedCornerShape(10.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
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

                Surface(
                    color = NavySecondary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = txn.transactionCode,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = NavySecondary,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = txn.itemName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary)
                    )
                    Text(
                        text = "${txn.transactionType.displayName} ${txn.saleType?.let { "(${it.displayName})" } ?: ""}${txn.location?.let { " • $it" } ?: ""}",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "Stock: Shop(${txn.shopStockBefore} ➔ ${txn.shopStockAfter}) Godown(${txn.godownStockBefore} ➔ ${txn.godownStockAfter})",
                        style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline)
                    )
                }

                Text(
                    text = "${txn.quantity} units",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (txn.isReversed) {
                    Surface(
                        color = LowStockRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "REVERSED",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = LowStockRed,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onViewDetailsClick, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = "View Movement Details",
                            tint = NavyPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (isAdmin && !txn.isReversed && txn.transactionType != TransactionType.REVERSAL) {
                        TextButton(
                            onClick = onReverseClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Reverse",
                                tint = LowStockRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reverse", color = LowStockRed, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Details",
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
fun StockMovementDetailsDialog(
    txn: StockTransaction,
    onDismiss: () -> Unit
) {
    val sdfDate = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    val sdfTime = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
    val dateStr = sdfDate.format(Date(txn.timestamp))
    val timeStr = sdfTime.format(Date(txn.timestamp))

    val direction = when (txn.transactionType) {
        TransactionType.OPENING_STOCK, TransactionType.STOCK_ENTRY, TransactionType.RETURN, TransactionType.ADJUSTMENT_ADD -> "IN (+)"
        TransactionType.SALE, TransactionType.ADJUSTMENT_SUBTRACT -> "OUT (-)"
        TransactionType.GODOWN_TO_SHOP_TRANSFER -> "TRANSFER (Godown ➔ Shop)"
        else -> "N/A"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stock Movement Details", fontWeight = FontWeight.Bold, color = NavyPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailRow("Item Name", txn.itemName, isBold = true)
                DetailRow("Item Code", txn.itemCode, isBold = true)
                DetailRow("Transaction Type", txn.transactionType.displayName, isBold = true)
                DetailRow("Transaction Number", txn.transactionCode, isBold = true)
                txn.location?.let { DetailRow("Location", it.name) }
                txn.sourceLocation?.let { DetailRow("Source Location", it.name) }
                txn.destinationLocation?.let { DetailRow("Destination Location", it.name) }
                DetailRow("Quantity", "${txn.quantity}", isBold = true)
                DetailRow("Direction", direction, isBold = true)
                DetailRow("Stock Before", "Shop: ${txn.shopStockBefore}, Godown: ${txn.godownStockBefore}")
                DetailRow("Stock After", "Shop: ${txn.shopStockAfter}, Godown: ${txn.godownStockAfter}", isBold = true)
                DetailRow("Reference Number", txn.referenceId.orEmpty().ifBlank { "N/A" })
                DetailRow("Remarks", txn.remarks.ifBlank { "N/A" })
                DetailRow("Created By", "${txn.username} (${txn.userRole.name})")
                DetailRow("Created Date", dateStr)
                DetailRow("Created Time", timeStr)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)) {
                Text("Close")
            }
        }
    )
}
