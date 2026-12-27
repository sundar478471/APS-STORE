package com.abiramipaperstores.inventory.items

import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.StockStatus
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.transactions.TransactionViewModel
import com.abiramipaperstores.inventory.ui.components.ConfirmDialog
import com.abiramipaperstores.inventory.ui.components.RecentTxnItemCard
import com.abiramipaperstores.inventory.ui.components.StockBadge
import com.abiramipaperstores.inventory.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemDetailScreen(
    itemId: Long,
    viewModel: ItemViewModel,
    txnViewModel: TransactionViewModel,
    currentUser: User?,
    onNavigateBack: () -> Unit,
    onNavigateToEdit: (Long) -> Unit,
    onNavigateToOpeningStock: (Long) -> Unit,
    onNavigateToStockEntry: (Long) -> Unit,
    onNavigateToTransfer: (Long) -> Unit,
    onNavigateToSale: (Long) -> Unit,
    onNavigateToReturn: (Long) -> Unit,
    onNavigateToAdjustment: (Long) -> Unit,
    onNavigateToStockHistory: (Long) -> Unit,
) {
    var paperItem by remember { mutableStateOf<PaperItem?>(null) }
    val itemTxns by txnViewModel.allTransactions.collectAsState()

    var isRefreshing by remember { mutableStateOf(value = false) }
    var showDeleteDialog by remember { mutableStateOf(value = false) }

    val loadItem = {
        paperItem = null
        isRefreshing = true
    }

    LaunchedEffect(itemId, isRefreshing) {
        paperItem = viewModel.getItemForDetail(itemId)
        isRefreshing = false
    }

    val filteredTxns = remember(itemTxns, itemId) {
        itemTxns.filter { it.itemId == itemId }
    }

    val isAdmin = currentUser?.hasPermission(Permission.MANAGE_ITEMS) == true

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(paperItem?.name ?: "Item Detail", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (isAdmin && (paperItem != null)) {
                        IconButton(onClick = { onNavigateToEdit(itemId) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Item")
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Item", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (paperItem == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            val item = paperItem!!
            val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Main Info Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                color = NavySecondary.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = item.code,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = NavySecondary,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            // Active / Inactive Badge
                            Surface(
                                color = if (item.isActive) GodownGreen.copy(alpha = 0.12f) else LowStockRed.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (item.isActive) "ACTIVE" else "INACTIVE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (item.isActive) GodownGreen else LowStockRed,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )

                        HorizontalDivider()

                        DetailGridRow("Category", item.categoryName, "Brand", item.brandName.ifBlank { "Generic" })
                        DetailGridRow("GSM", if (item.gsm > 0) "${item.gsm} GSM" else "N/A", "Size", item.size.ifBlank { "N/A" })
                        DetailGridRow("Unit", item.unitSymbol, "Minimum Stock", "${item.minimumStock} ${item.unitSymbol}")
                        DetailGridRow("Created Date", sdf.format(Date(item.createdAt)), "Last Updated", sdf.format(Date(item.updatedAt)))
                    }
                }

                // Opening Stock vs. Current Stock Separate Breakdown Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Opening Stock vs Current Stock", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        Text(
                            "Rule: Opening stock is static; Current stock reflects all movements.",
                            style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline)
                        )

                        HorizontalDivider()

                        // Opening Stock Row
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text("Opening Stock", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline))
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "Shop: ${item.openingShopStock} | Godown: ${item.openingGodownStock}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total Opening", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline))
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "${item.openingShopStock + item.openingGodownStock} ${item.unitSymbol}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = NavySecondary)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Current Stock Row
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text("Current Stock", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline))
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "Shop: ${item.shopStock} | Godown: ${item.godownStock}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Total Current", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline))
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "${item.totalStock} ${item.unitSymbol}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = GodownGreen)
                                )
                            }
                        }
                    }
                }

                // Live Stock Breakdown Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Inventory Stock Breakdown", fontWeight = FontWeight.Bold)

                            // Status badge
                            val (statusText, statusColor) = when (item.stockStatus) {
                                StockStatus.IN_STOCK -> "IN STOCK" to GodownGreen
                                StockStatus.LOW_STOCK -> "LOW STOCK" to AmberAccent
                                StockStatus.OUT_STOCK -> "OUT OF STOCK" to LowStockRed
                            }

                            Surface(
                                color = statusColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "● $statusText",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = statusColor,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        StockBadge(
                            shopStock = item.shopStock,
                            godownStock = item.godownStock,
                            unitSymbol = item.unitSymbol,
                            reorderLevel = item.minimumStock,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Role-Based Operations Bar
                Text("Permitted Quick Operations", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onNavigateToSale(itemId) },
                            colors = ButtonDefaults.buttonColors(containerColor = ShopBlue),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sale")
                        }

                        Button(
                            onClick = { onNavigateToTransfer(itemId) },
                            colors = ButtonDefaults.buttonColors(containerColor = GodownGreen),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Transfer")
                        }

                        Button(
                            onClick = { onNavigateToReturn(itemId) },
                            colors = ButtonDefaults.buttonColors(containerColor = TotalStockPurple),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Return")
                        }
                    }

                    if (isAdmin) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { onNavigateToStockEntry(itemId) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Stock Entry")
                            }

                            OutlinedButton(
                                onClick = { onNavigateToOpeningStock(itemId) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Opening Stock")
                            }

                            OutlinedButton(
                                onClick = { onNavigateToAdjustment(itemId) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Adjustment")
                            }
                        }

                        // Toggle Active/Inactive button
                        OutlinedButton(
                            onClick = {
                                viewModel.toggleItemActiveStatus(itemId, item.isActive) {
                                    loadItem()
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (item.isActive) LowStockRed else GodownGreen
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (item.isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (item.isActive) "DEACTIVATE THIS ITEM" else "ACTIVATE THIS ITEM")
                        }
                    }
                }

                // View Full Stock History Button
                Button(
                    onClick = { onNavigateToStockHistory(itemId) },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("VIEW FULL ITEM STOCK HISTORY (LEDGER)", fontWeight = FontWeight.Bold)
                }

                // Recent Item Transactions Section
                Text("Item Transaction Ledger History", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                if (filteredTxns.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No stock transactions recorded for this item yet.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryLight),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredTxns.take(10).forEach { txn ->
                            RecentTxnItemCard(txn)
                        }
                    }
                }
            }
        }
    }

    // Delete Item Confirmation Dialog
    if (showDeleteDialog && (paperItem != null)) {
        ConfirmDialog(
            title = "Delete Product",
            message = "Are you sure you want to delete '${paperItem!!.name}' (${paperItem!!.code})?\n\nThis item will be removed from active inventory displays.",
            confirmText = "DELETE PRODUCT",
            onConfirm = {
                showDeleteDialog = false
                viewModel.deletePaperItem(itemId) {
                    onNavigateBack()
                }
            },
        ) {
            showDeleteDialog = false
        }
    }
}

@Composable
fun DetailGridRow(label1: String, value1: String, label2: String, value2: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label1, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline))
            Text(value1, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(label2, style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.outline))
            Text(value2, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}
