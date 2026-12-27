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
fun AddItemScreen(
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
    var gsm by remember { mutableStateOf("75") }
    var size by remember { mutableStateOf("A4") }
    var openingShopStock by remember { mutableStateOf("0") }
    var openingGodownStock by remember { mutableStateOf("0") }
    var minimumStock by remember { mutableStateOf("10") }

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(saveSuccess) {
        if (saveSuccess) {
            viewModel.clearStatus()
            onNavigateBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Paper Item Master", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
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
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("Item Code / SKU (e.g., JK-A4-75)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Paper Name (e.g., A4 JK 75 GSM)") },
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
                    label = { Text("Size (e.g. A4, A3, FS)") },
                    modifier = Modifier.weight(1f),
                )
            }

            Text("Initial Opening Stock", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = openingShopStock,
                    onValueChange = { openingShopStock = it },
                    label = { Text("Shop Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = openingGodownStock,
                    onValueChange = { openingGodownStock = it },
                    label = { Text("Godown Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = minimumStock,
                onValueChange = { minimumStock = it },
                label = { Text("Minimum Stock Threshold (Low Stock Alert)") },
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
                    viewModel.addPaperItem(
                        code = code,
                        name = name,
                        categoryId = selectedCategoryId,
                        brandId = selectedBrandId,
                        unitId = selectedUnitId,
                        gsmText = gsm,
                        size = size,
                        shopStockText = openingShopStock,
                        godownStockText = openingGodownStock,
                        minimumStockText = minimumStock,
                    )
                },
                enabled = !isSaving && code.isNotBlank() && name.isNotBlank() && (selectedCategoryId != 0L) && (selectedUnitId != 0L),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                } else {
                    Text("SAVE ITEM MASTER", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
