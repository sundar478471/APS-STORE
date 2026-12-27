package com.abiramipaperstores.inventory.transactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.ui.components.ConfirmDialog
import com.abiramipaperstores.inventory.ui.components.SearchableDropdown
import com.abiramipaperstores.inventory.ui.theme.GodownGreen
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.ShopBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TransferStockScreen(
    viewModel: TransactionViewModel,
    preSelectedItemId: Long? = null,
    onNavigateBack: () -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val txnSuccess by viewModel.txnSuccess.collectAsState()

    var selectedItemId by remember { mutableLongStateOf(preSelectedItemId ?: 0L) }
    var fromLocation by remember { mutableStateOf(StockLocation.GODOWN) } // Default Godown -> Shop
    var toLocation by remember { mutableStateOf(StockLocation.SHOP) }
    var quantityText by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }

    var showConfirmDialog by remember { mutableStateOf(value = false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(items) {
        if (selectedItemId == 0L && items.isNotEmpty()) {
            selectedItemId = items.first().id
        }
    }

    LaunchedEffect(txnSuccess) {
        if (txnSuccess) {
            viewModel.resetState()
            onNavigateBack()
        }
    }

    val selectedItem = items.find { it.id == selectedItemId }
    val requestedQty = quantityText.toIntOrNull() ?: 0

    val sourceStock = if (fromLocation == StockLocation.GODOWN) (selectedItem?.godownStock ?: 0) else (selectedItem?.shopStock ?: 0)
    val destStock = if (toLocation == StockLocation.GODOWN) (selectedItem?.godownStock ?: 0) else (selectedItem?.shopStock ?: 0)

    val sourceStockAfter = sourceStock - requestedQty
    val destStockAfter = destStock + requestedQty

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transfer Stock (Godown ⇄ Shop)", fontWeight = FontWeight.Bold) },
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
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = GodownGreen.copy(alpha = 0.1f))
            ) {
                Text(
                    text = "Rule: Internal stock transfer moves stock between Godown and Shop without changing total inventory.",
                    style = MaterialTheme.typography.bodySmall.copy(color = GodownGreen),
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Direction Selector
            Text("Transfer Direction:", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = fromLocation == StockLocation.GODOWN,
                    onClick = {
                        fromLocation = StockLocation.GODOWN
                        toLocation = StockLocation.SHOP
                    },
                    label = { Text("GODOWN ➔ SHOP") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = fromLocation == StockLocation.SHOP,
                    onClick = {
                        fromLocation = StockLocation.SHOP
                        toLocation = StockLocation.GODOWN
                    },
                    label = { Text("SHOP ➔ GODOWN") },
                    modifier = Modifier.weight(1f)
                )
            }

            // Item Dropdown
            SearchableDropdown(
                items = items,
                selectedItem = selectedItem,
                itemLabel = { 
                    val avail = if (fromLocation == StockLocation.GODOWN) it.godownStock else it.shopStock
                    "${it.name} [${fromLocation.name}: $avail ${it.unitSymbol}]" 
                },
                onItemSelected = { selectedItemId = it?.id ?: 0L },
                label = "Paper Item",
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedItem != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Available in ${fromLocation.name}:")
                            Text("$sourceStock ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = GodownGreen)
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Current in ${toLocation.name}:")
                            Text("$destStock ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = ShopBlue)
                        }
                        if (requestedQty > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("${fromLocation.name} After Transfer:")
                                Text("$sourceStockAfter ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = if (sourceStockAfter >= 0) NavyPrimary else MaterialTheme.colorScheme.error)
                            }
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("${toLocation.name} After Transfer:")
                                Text("$destStockAfter ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Transfer Quantity *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Remarks / Notes (Optional)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(bringIntoViewRequester)
                    .onFocusEvent { focusState ->
                        if (focusState.isFocused) {
                            coroutineScope.launch {
                                bringIntoViewRequester.bringIntoView()
                            }
                        }
                    }
            )

            if (errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { showConfirmDialog = true },
                enabled = !isProcessing && selectedItemId != 0L && requestedQty > 0 && sourceStock >= requestedQty,
                colors = ButtonDefaults.buttonColors(containerColor = GodownGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("TRANSFER STOCK", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showConfirmDialog && selectedItem != null) {
        ConfirmDialog(
            title = "Confirm Stock Transfer",
            message = "Item: ${selectedItem.name}\n" +
                    "Transfer Direction: ${fromLocation.name} ➔ ${toLocation.name}\n" +
                    "Quantity: $requestedQty ${selectedItem.unitSymbol}\n\n" +
                    "${fromLocation.name} After: $sourceStockAfter\n" +
                    "${toLocation.name} After: $destStockAfter\n\n" +
                    "Confirm transfer?",
            confirmText = "TRANSFER",
            onConfirm = {
                showConfirmDialog = false
                viewModel.recordStockTransfer(
                    itemId = selectedItemId,
                    fromLocation = fromLocation,
                    toLocation = toLocation,
                    quantityText = quantityText,
                    remarks = remarks.ifBlank { "Transferred from ${fromLocation.name} to ${toLocation.name}" }
                )
            },
        ) {
            showConfirmDialog = false
        }
    }
}
