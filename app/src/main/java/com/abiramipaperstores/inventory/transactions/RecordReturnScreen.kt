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
import com.abiramipaperstores.inventory.ui.theme.ShopBlue
import com.abiramipaperstores.inventory.ui.theme.TotalStockPurple
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RecordReturnScreen(
    viewModel: TransactionViewModel,
    preSelectedItemId: Long? = null,
    onNavigateBack: () -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val isProcessing by viewModel.isProcessing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val txnSuccess by viewModel.txnSuccess.collectAsState()

    var selectedItemId by remember { mutableLongStateOf(preSelectedItemId ?: 0L) }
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
                title = { Text("Record Return", fontWeight = FontWeight.Bold) },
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
                colors = CardDefaults.cardColors(containerColor = TotalStockPurple.copy(alpha = 0.12f))
            ) {
                Text(
                    text = "Rule: Returned paper items directly increase SHOP Stock.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TotalStockPurple),
                    modifier = Modifier.padding(12.dp)
                )
            }

            SearchableDropdown(
                items = items,
                selectedItem = selectedItem,
                itemLabel = { "${it.name} (${it.code})" },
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
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text("Current Shop Stock:")
                        Text(
                            "${selectedItem.shopStock} ${selectedItem.unitSymbol}",
                            fontWeight = FontWeight.Bold,
                            color = ShopBlue
                        )
                    }
                }
            }

            OutlinedTextField(
                value = quantityText,
                onValueChange = { quantityText = it },
                label = { Text("Returned Quantity") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = remarks,
                onValueChange = { remarks = it },
                label = { Text("Reason for Return / Remarks") },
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
                    viewModel.recordReturn(
                        itemId = selectedItemId,
                        quantityText = quantityText,
                        remarks = remarks
                    )
                },
                enabled = !isProcessing && selectedItemId != 0L && quantityText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TotalStockPurple),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("RECORD RETURN", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
