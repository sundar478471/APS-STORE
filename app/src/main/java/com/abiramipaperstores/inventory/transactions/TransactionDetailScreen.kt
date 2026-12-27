package com.abiramipaperstores.inventory.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.StockTransaction
import com.abiramipaperstores.inventory.models.TransactionType
import com.abiramipaperstores.inventory.ui.theme.GodownGreen
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.ShopBlue
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailScreen(
    txnId: Long,
    viewModel: TransactionViewModel,
    onNavigateBack: () -> Unit,
) {
    var txn by remember { mutableStateOf<StockTransaction?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(txnId) {
        txn = viewModel.getTransactionById(txnId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Stock Ledger Detail", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (txn == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val t = txn!!
            val sdf = SimpleDateFormat("dd MMMM yyyy, hh:mm:ss a", Locale.getDefault())
            val dateStr = sdf.format(Date(t.timestamp))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!t.isReversed) {
                    Button(
                        onClick = { showEditDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EDIT TRANSACTION DETAILS", fontWeight = FontWeight.Bold)
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SYSTEM IDENTIFIERS & AUDIT", fontWeight = FontWeight.Bold, color = NavyPrimary, style = MaterialTheme.typography.labelMedium)
                        DetailRow("Record DB ID", t.id.toString())
                        DetailRow("Transaction Code", t.transactionCode, isBold = true)
                        DetailRow("Client Request ID", t.clientRequestId)
                        val refId = t.referenceId
                        if (!refId.isNullOrBlank()) {
                            DetailRow("Reference / Invoice / Bill ID", refId, isBold = true)
                        }
                        DetailRow("Date & Time", dateStr, isBold = true)
                        DetailRow("Transaction Status", if (t.isReversed) "REVERSED" else "COMPLETED", isBold = true)
                        if (t.isReversed && (t.reversedTransactionId != null)) {
                            DetailRow("Reversal Transaction ID", "${t.reversedTransactionId}")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text("PAPER PRODUCT DETAILS", fontWeight = FontWeight.Bold, color = NavyPrimary, style = MaterialTheme.typography.labelMedium)
                        DetailRow("Item Name", t.itemName, isBold = true)
                        DetailRow("Item Code", t.itemCode, isBold = true)
                        DetailRow("Item ID", "${t.itemId}")

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text("MOVEMENT & LOCATION DETAILS", fontWeight = FontWeight.Bold, color = NavyPrimary, style = MaterialTheme.typography.labelMedium)
                        DetailRow("Transaction Type", t.transactionType.displayName, isBold = true)
                        t.saleType?.let { DetailRow("Sale Classification", it.displayName) }
                        if (t.location != null) DetailRow("Primary Location", t.location.name)

                        if (t.transactionType == TransactionType.GODOWN_TO_SHOP_TRANSFER) {
                            DetailRow("Source Location", "GODOWN", isBold = true)
                            DetailRow("Destination Location", "SHOP", isBold = true)
                        } else {
                            if (t.sourceLocation != null) DetailRow("Source Location", t.sourceLocation.name)
                            if (t.destinationLocation != null) DetailRow("Destination Location", t.destinationLocation.name)
                        }

                        DetailRow("Quantity Change", "${t.quantity} units", isBold = true)

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text("REMARKS & NOTES", fontWeight = FontWeight.Bold, color = NavyPrimary, style = MaterialTheme.typography.labelMedium)
                        DetailRow("Remarks / Reason / Notes", t.remarks.ifBlank { "N/A" }, isBold = true)
                    }
                }

                Text("Stock Ledger State Changes", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SHOP STOCK", fontWeight = FontWeight.Bold, color = ShopBlue)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Before: ${t.shopStockBefore}")
                            Text("➔")
                            Text("After: ${t.shopStockAfter}", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider()

                        Text("GODOWN STOCK", fontWeight = FontWeight.Bold, color = GodownGreen)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Before: ${t.godownStockBefore}")
                            Text("➔")
                            Text("After: ${t.godownStockAfter}", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider()

                        val totalBefore = t.shopStockBefore + t.godownStockBefore
                        val totalAfter = t.shopStockAfter + t.godownStockAfter
                        Text("TOTAL STOCK", fontWeight = FontWeight.Bold, color = NavyPrimary)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Before: $totalBefore")
                            Text("➔")
                            Text("After: $totalAfter", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (showEditDialog) {
                EditTransactionDialog(
                    txn = t,
                    viewModel = viewModel,
                    onDismiss = { showEditDialog = false },
                    onSuccess = {
                        showEditDialog = false
                        scope.launch {
                            txn = viewModel.getTransactionById(txnId)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun EditTransactionDialog(
    txn: StockTransaction,
    viewModel: TransactionViewModel,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    var quantityText by remember { mutableStateOf(txn.quantity.toString()) }
    var remarks by remember { mutableStateOf(txn.remarks) }
    var referenceId by remember { mutableStateOf(txn.referenceId.orEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaction (${txn.transactionCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Update transaction details. Stock levels will be adjusted automatically in the database.", style = MaterialTheme.typography.bodySmall)

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = { quantityText = it },
                    label = { Text("Quantity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = referenceId,
                    onValueChange = { referenceId = it },
                    label = { Text("Reference / Invoice ID (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Remarks / Notes / Reason") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = quantityText.toIntOrNull()
                    if (qty == null || qty <= 0) {
                        errorMessage = "Please enter a valid quantity greater than 0."
                        return@Button
                    }
                    isSaving = true
                    viewModel.updateTransaction(
                        transactionId = txn.id,
                        quantityText = quantityText,
                        remarks = remarks,
                        referenceId = referenceId.ifBlank { null }
                    ) {
                        isSaving = false
                        onSuccess()
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                } else {
                    Text("Save Changes")
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun DetailRow(label: String, value: String, isBold: Boolean = false) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.outline))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
            )
        )
    }
}
