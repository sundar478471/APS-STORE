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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.ui.components.SearchableDropdown
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StockEntryScreen(
    viewModel: TransactionViewModel,
    preSelectedItemId: Long? = null,
    onNavigateBack: () -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val txnSuccess by viewModel.txnSuccess.collectAsState()

    var selectedItemId by remember { mutableLongStateOf(preSelectedItemId ?: 0L) }
    var selectedLocation by remember { mutableStateOf(StockLocation.GODOWN) } // Default new stock to Godown
    var quantityText by remember { mutableStateOf("") }
    var remarks by remember { mutableStateOf("") }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New Stock Entry / Purchase In", fontWeight = FontWeight.Bold) },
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
                colors = CardDefaults.cardColors(containerColor = NavyPrimary.copy(alpha = 0.1f))
            ) {
                Text(
                    text = "Rule: New stock entries / purchase arrivals increase stock at the selected destination location (Godown / Shop).",
                    style = MaterialTheme.typography.bodySmall.copy(color = NavyPrimary),
                    modifier = Modifier.padding(12.dp)
                )
            }

            // Item Dropdown
            SearchableDropdown(
                items = items,
                selectedItem = selectedItem,
                itemLabel = { "${it.name} (${it.code})" },
                onItemSelected = { selectedItemId = it?.id ?: 0L },
                label = "Paper Item",
                modifier = Modifier.fillMaxWidth()
            )

            Text("Select Stock Destination Location:", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(
                    selected = selectedLocation == StockLocation.GODOWN,
                    onClick = { selectedLocation = StockLocation.GODOWN },
                    label = { Text("GODOWN (Recommended)") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = selectedLocation == StockLocation.SHOP,
                    onClick = { selectedLocation = StockLocation.SHOP },
                    label = { Text("SHOP") },
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedItem != null) {
                val currentLocStock = if (selectedLocation == StockLocation.SHOP) selectedItem.shopStock else selectedItem.godownStock
                val addedQty = quantityText.toIntOrNull() ?: 0
                val newStock = currentLocStock + addedQty

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Current ${selectedLocation.name} Stock:")
                            Text("$currentLocStock ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold)
                        }
                        if (addedQty > 0) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("New ${selectedLocation.name} Stock After Entry:", fontWeight = FontWeight.Bold, color = NavyPrimary)
                                Text("$newStock ${selectedItem.unitSymbol}", fontWeight = FontWeight.Bold, color = NavyPrimary)
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Quantity Arrived *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Supplier / Invoice Remarks (Optional)") },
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
                onClick = {
                    viewModel.recordStockEntry(
                        itemId = selectedItemId,
                        location = selectedLocation,
                        quantityText = quantityText,
                        remarks = remarks
                    )
                },
                enabled = !isProcessing && selectedItemId != 0L && (quantityText.toIntOrNull() ?: 0) > 0,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("RECORD STOCK ENTRY", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
