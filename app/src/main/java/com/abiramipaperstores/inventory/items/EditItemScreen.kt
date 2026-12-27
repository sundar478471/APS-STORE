package com.abiramipaperstores.inventory.items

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.ui.components.SearchableDropdown
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditItemScreen(
    itemId: Long,
    viewModel: ItemViewModel,
    onNavigateBack: () -> Unit,
) {
    val categories by viewModel.categories.collectAsState()
    val brands by viewModel.brands.collectAsState()
    val units by viewModel.units.collectAsState()

    val isSaving by viewModel.isSaving.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val saveSuccess by viewModel.saveSuccess.collectAsState()

    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableLongStateOf(0L) }
    var selectedBrandId by remember { mutableStateOf<Long?>(null) }
    var selectedUnitId by remember { mutableLongStateOf(0L) }
    var gsm by remember { mutableStateOf("0") }
    var size by remember { mutableStateOf("") }
    var minimumStock by remember { mutableStateOf("10") }
    var shopStock by remember { mutableIntStateOf(0) }
    var godownStock by remember { mutableIntStateOf(0) }
    var isLoaded by remember { mutableStateOf(value = false) }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(itemId) {
        val item = viewModel.getItemForDetail(itemId)
        if (item != null) {
            code = item.code
            name = item.name
            selectedCategoryId = item.categoryId
            selectedBrandId = item.brandId
            selectedUnitId = item.unitId
            gsm = item.gsm.toString()
            size = item.size
            minimumStock = item.minimumStock.toString()
            shopStock = item.shopStock
            godownStock = item.godownStock
            isLoaded = true
        }
    }

    LaunchedEffect(saveSuccess) {
        if (saveSuccess) {
            viewModel.clearStatus()
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit Item Master", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!isLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Text(
                        text = "Current Live Stocks — Shop: $shopStock, Godown: $godownStock (Total: ${shopStock + godownStock})\n" +
                                "Note: Stock changes are tracked through Stock Entry, Sales, Transfers & Opening Stock to maintain audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Item Code / SKU") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Paper Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                SearchableDropdown(
                    items = categories,
                    selectedItem = categories.find { it.id == selectedCategoryId },
                    itemLabel = { it.name },
                    onItemSelected = { cat -> if (cat != null) selectedCategoryId = cat.id },
                    label = "Category",
                    placeholder = "Select Category",
                    modifier = Modifier.fillMaxWidth()
                )

                SearchableDropdown(
                    items = brands,
                    selectedItem = selectedBrandId?.let { id -> brands.find { it.id == id } },
                    itemLabel = { it.name },
                    onItemSelected = { b -> selectedBrandId = b?.id },
                    label = "Brand (Optional)",
                    placeholder = "Select Brand (Optional)",
                    modifier = Modifier.fillMaxWidth()
                )

                SearchableDropdown(
                    items = units,
                    selectedItem = units.find { it.id == selectedUnitId },
                    itemLabel = { "${it.name} (${it.symbol})" },
                    onItemSelected = { u -> if (u != null) selectedUnitId = u.id },
                    label = "Unit of Measurement",
                    placeholder = "Select Unit of Measurement",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = gsm,
                        onValueChange = { gsm = it },
                        label = { Text("GSM") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = size,
                        onValueChange = { size = it },
                        label = { Text("Size") },
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = minimumStock,
                    onValueChange = { minimumStock = it },
                    label = { Text("Minimum Stock Threshold") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(bringIntoViewRequester)
                        .onFocusEvent { focusState ->
                            if (focusState.isFocused) {
                                coroutineScope.launch {
                                    bringIntoViewRequester.bringIntoView()
                                }
                            }
                        },
                )

                if (statusMessage != null) {
                    Text(
                        text = statusMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        viewModel.updatePaperItem(
                            itemId = itemId,
                            code = code,
                            name = name,
                            categoryId = selectedCategoryId,
                            brandId = selectedBrandId,
                            unitId = selectedUnitId,
                            gsmText = gsm,
                            size = size,
                            minimumStockText = minimumStock,
                        )
                    },
                    enabled = !isSaving && code.isNotBlank() && name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                    } else {
                        Text("UPDATE ITEM MASTER", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
