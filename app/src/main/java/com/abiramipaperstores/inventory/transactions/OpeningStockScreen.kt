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
import androidx.compose.material3.MenuAnchorType
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.ui.components.SearchableDropdown
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.models.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OpeningStockScreen(
    itemId: Long,
    viewModel: TransactionViewModel,
    onNavigateBack: () -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val txnSuccess by viewModel.txnSuccess.collectAsState()
    val allTxns by viewModel.allTransactions.collectAsState()

    var selectedItemId by remember { mutableLongStateOf(itemId) }
    var shopStockText by remember { mutableStateOf("0") }
    var godownStockText by remember { mutableStateOf("0") }
    var remarks by remember { mutableStateOf("Initial Opening Stock Setup") }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(itemId, items, allTxns) {
        val target = items.find { it.id == itemId } ?: items.firstOrNull()
        if (target != null) {
            selectedItemId = target.id
            val existingOpenTxn = allTxns.find { it.itemId == target.id && it.transactionType == TransactionType.OPENING_STOCK }
            if (existingOpenTxn != null) {
                shopStockText = existingOpenTxn.shopStockAfter.toString()
                godownStockText = existingOpenTxn.godownStockAfter.toString()
                if (existingOpenTxn.remarks.isNotBlank()) {
                    remarks = existingOpenTxn.remarks
                }
            } else {
                shopStockText = target.shopStock.toString()
                godownStockText = target.godownStock.toString()
            }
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
                title = { Text("Opening Stock Entry", fontWeight = FontWeight.Bold) },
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
                    text = "Rule: Setting Opening Stock creates an 'OPENING_STOCK' ledger transaction for full auditability.",
                    style = MaterialTheme.typography.bodySmall.copy(color = NavyPrimary),
                    modifier = Modifier.padding(12.dp)
                )
            }

            SearchableDropdown(
                items = items,
                selectedItem = selectedItem,
                itemLabel = { "${it.name} (${it.code})" },
                onItemSelected = { item ->
                    selectedItemId = item?.id ?: 0L
                    if (item != null) {
                        val existingOpenTxn = allTxns.find { it.itemId == item.id && it.transactionType == TransactionType.OPENING_STOCK }
                        if (existingOpenTxn != null) {
                            shopStockText = existingOpenTxn.shopStockAfter.toString()
                            godownStockText = existingOpenTxn.godownStockAfter.toString()
                        } else {
                            shopStockText = item.shopStock.toString()
                            godownStockText = item.godownStock.toString()
                        }
                    }
                },
                label = "Paper Item",
                modifier = Modifier.fillMaxWidth()
            )

            Text("Enter Opening Stock Quantities:", fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = shopStockText,
                    onValueChange = { shopStockText = it },
                    label = { Text("Shop Opening Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    value = godownStockText,
                    onValueChange = { godownStockText = it },
                    label = { Text("Godown Opening Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Remarks / Audit Note") },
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
                    viewModel.recordOpeningStock(
                        itemId = selectedItemId,
                        shopQtyText = shopStockText,
                        godownQtyText = godownStockText,
                        remarks = remarks
                    )
                },
                enabled = (!isProcessing) && (selectedItemId != 0L),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("SAVE OPENING STOCK", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
