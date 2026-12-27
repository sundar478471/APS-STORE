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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.SaleType
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.ui.components.ConfirmDialog
import com.abiramipaperstores.inventory.ui.components.SearchableDropdown
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.ui.theme.ShopBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecordSaleScreen(
    viewModel: TransactionViewModel,
    preSelectedItemId: Long? = null,
    onNavigateBack: () -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val txnSuccess by viewModel.txnSuccess.collectAsState()

    var selectedItemId by remember { mutableLongStateOf(preSelectedItemId ?: 0L) }
    var selectedLocation by remember { mutableStateOf(StockLocation.SHOP) }
    var quantityText by remember { mutableStateOf("") }
    var selectedSaleType by remember { mutableStateOf(SaleType.RETAIL_SALE) }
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

    val availableStock = if (selectedLocation == StockLocation.SHOP) (selectedItem?.shopStock ?: 0) else (selectedItem?.godownStock ?: 0)
    val stockAfterSale = availableStock - requestedQty

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Record Sale / Stock Out", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = NavyPrimary)
                    Text("Loading inventory items...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                }
            }
        } else {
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
                colors = CardDefaults.cardColors(containerColor = ShopBlue.copy(alpha = 0.1f))
            ) {
                Text(
                    text = "Rule: Sales/Stock-Out reduces stock from selected location. NO billing, invoice, or GST calculation.",
                    style = MaterialTheme.typography.bodySmall.copy(color = ShopBlue),
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Location Selector
            Text("Sale Location", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StockLocation.entries.forEach { loc ->
                    FilterChip(
                        selected = selectedLocation == loc,
                        onClick = { selectedLocation = loc },
                        label = { Text(loc.name) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Item Dropdown
            SearchableDropdown(
                items = items,
                selectedItem = selectedItem,
                itemLabel = { 
                    val avail = if (selectedLocation == StockLocation.SHOP) it.shopStock else it.godownStock
                    "${it.name} [${selectedLocation.name}: $avail ${it.unitSymbol}]" 
                },
                onItemSelected = { selectedItemId = it?.id ?: 0L },
                label = "Paper Item",
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedItem != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Available in ${selectedLocation.name}:")
                            Text("$availableStock ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = ShopBlue)
                        }
                        if (requestedQty > 0) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("${selectedLocation.name} Stock After Sale:", fontWeight = FontWeight.Bold)
                                Text(
                                    "$stockAfterSale ${selectedItem.unitSymbol}",
                                    fontWeight = FontWeight.Bold,
                                    color = if (stockAfterSale >= 0) NavyPrimary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Quantity Sold") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Sale Type Options
            Text("Sale Type", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SaleType.entries.forEach { st ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedSaleType == st,
                            onClick = { selectedSaleType = st }
                        )
                        Text(st.displayName, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Remarks (e.g. Sold to customer, Retail sale) *") },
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

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { showConfirmDialog = true },
                enabled = !isProcessing && selectedItemId != 0L && requestedQty > 0 && availableStock >= requestedQty,
                colors = ButtonDefaults.buttonColors(containerColor = ShopBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("RECORD SALE", fontWeight = FontWeight.Bold)
                }
            }
        }
      }
    }

    if (showConfirmDialog && selectedItem != null) {
        ConfirmDialog(
            title = "Confirm Sale",
            message = "Item: ${selectedItem.name}\n" +
                    "Location: ${selectedLocation.name}\n" +
                    "Quantity Sold: $requestedQty ${selectedItem.unitSymbol}\n" +
                    "Sale Type: ${selectedSaleType.displayName}\n\n" +
                    "Current ${selectedLocation.name} Stock: $availableStock\n" +
                    "${selectedLocation.name} Stock After Sale: $stockAfterSale ${selectedItem.unitSymbol}\n\n" +
                    "Confirm recording this sale transaction?",
            confirmText = "RECORD SALE",
            onConfirm = {
                showConfirmDialog = false
                viewModel.recordSale(
                    itemId = selectedItemId,
                    location = selectedLocation,
                    quantityText = quantityText,
                    saleType = selectedSaleType,
                    remarks = remarks.ifBlank { "Sold to customer (${selectedSaleType.displayName})" }
                )
            },
        ) {
            showConfirmDialog = false
        }
    }
}
