package com.abiramipaperstores.inventory.items

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.Brand
import com.abiramipaperstores.inventory.models.Category
import com.abiramipaperstores.inventory.models.PaperUnit
import com.abiramipaperstores.inventory.ui.components.ConfirmDialog
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryBrandUnitScreen(
    viewModel: ItemViewModel,
    onNavigateBack: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Categories, 1: Brands, 2: Units
    val categories by viewModel.filteredCategories.collectAsState()
    val brands by viewModel.filteredBrands.collectAsState()
    val units by viewModel.filteredUnits.collectAsState()

    val totalCategoriesCount by viewModel.totalCategoriesCount.collectAsState()
    val totalBrandsCount by viewModel.totalBrandsCount.collectAsState()
    val totalUnitsCount by viewModel.totalUnitsCount.collectAsState()

    val catSearchQuery by viewModel.categorySearchQuery.collectAsState()
    val brandSearchQuery by viewModel.brandSearchQuery.collectAsState()
    val unitSearchQuery by viewModel.unitSearchQuery.collectAsState()

    val statusMessage by viewModel.statusMessage.collectAsState()

    var showAddDialog by remember { mutableStateOf(value = false) }

    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var editingBrand by remember { mutableStateOf<Brand?>(null) }
    var editingUnit by remember { mutableStateOf<PaperUnit?>(null) }

    var deletingCategory by remember { mutableStateOf<Category?>(null) }
    var deletingBrand by remember { mutableStateOf<Brand?>(null) }
    var deletingUnit by remember { mutableStateOf<PaperUnit?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories, Brands & Units", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = NavyPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Master Entry")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (statusMessage != null) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusMessage!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearStatus() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Categories") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Brands") },
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Units") },
                )
            }

            when (selectedTab) {
                0 -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Categories", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Total Categories: $totalCategoriesCount", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))

                        OutlinedTextField(
                            value = catSearchQuery,
                            onValueChange = { viewModel.setCategorySearchQuery(it) },
                            placeholder = { Text("Search categories...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (catSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.setCategorySearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (categories.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No categories found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(categories) { cat ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cat.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                                if (cat.description.isNotBlank()) {
                                                    Text(cat.description, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                            Row {
                                                IconButton(onClick = { editingCategory = cat }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = NavyPrimary)
                                                }
                                                IconButton(onClick = { deletingCategory = cat }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Brands", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Total Brands: $totalBrandsCount", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))

                        OutlinedTextField(
                            value = brandSearchQuery,
                            onValueChange = { viewModel.setBrandSearchQuery(it) },
                            placeholder = { Text("Search brands...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (brandSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.setBrandSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (brands.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No brands found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(brands) { b ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                b.name,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row {
                                                IconButton(onClick = { editingBrand = b }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = NavyPrimary)
                                                }
                                                IconButton(onClick = { deletingBrand = b }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Units", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Total Units: $totalUnitsCount", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(2.dp))

                        OutlinedTextField(
                            value = unitSearchQuery,
                            onValueChange = { viewModel.setUnitSearchQuery(it) },
                            placeholder = { Text("Search units (name or symbol)...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (unitSearchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.setUnitSearchQuery("") }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (units.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("No units found.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(units) { u ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(u.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                                Surface(
                                                    color = NavyPrimary.copy(alpha = 0.1f),
                                                    shape = RoundedCornerShape(4.dp),
                                                    modifier = Modifier.padding(top = 4.dp)
                                                ) {
                                                    Text(
                                                        u.symbol,
                                                        fontWeight = FontWeight.Bold,
                                                        color = NavyPrimary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            Row {
                                                IconButton(onClick = { editingUnit = u }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = NavyPrimary)
                                                }
                                                IconButton(onClick = { deletingUnit = u }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Dialog
    if (showAddDialog) {
        var inputName by remember { mutableStateOf("") }
        var inputExtra by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    when (selectedTab) {
                        0 -> "Add New Category"
                        1 -> "Add New Brand"
                        else -> "Add New Unit"
                    },
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = inputName,
                        onValueChange = { inputName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (selectedTab == 0) {
                        OutlinedTextField(
                            value = inputExtra,
                            onValueChange = { inputExtra = it },
                            label = { Text("Description (Optional)") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (selectedTab == 2) {
                        OutlinedTextField(
                            value = inputExtra,
                            onValueChange = { inputExtra = it },
                            label = { Text("Unit Symbol (e.g., rm, bdl, kg)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (selectedTab) {
                            0 -> viewModel.addCategory(inputName, inputExtra)
                            1 -> viewModel.addBrand(inputName)
                            2 -> viewModel.addUnit(inputName, inputExtra)
                        }
                        showAddDialog = false
                    },
                    enabled = inputName.isNotBlank() && ((selectedTab != 2) || inputExtra.isNotBlank()),
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Edit Category Dialog
    if (editingCategory != null) {
        var name by remember { mutableStateOf(editingCategory!!.name) }
        var desc by remember { mutableStateOf(editingCategory!!.description) }

        AlertDialog(
            onDismissRequest = { editingCategory = null },
            title = { Text("Edit Category", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateCategory(editingCategory!!.id, name, desc) {
                        editingCategory = null
                    }
                }, enabled = name.isNotBlank()) {
                    Text("Save")
                }
            },
            dismissButton = { OutlinedButton(onClick = { editingCategory = null }) { Text("Cancel") } }
        )
    }

    // Edit Brand Dialog
    if (editingBrand != null) {
        var name by remember { mutableStateOf(editingBrand!!.name) }

        AlertDialog(
            onDismissRequest = { editingBrand = null },
            title = { Text("Edit Brand", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Brand Name") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateBrand(editingBrand!!.id, name) {
                        editingBrand = null
                    }
                }, enabled = name.isNotBlank()) {
                    Text("Save")
                }
            },
            dismissButton = { OutlinedButton(onClick = { editingBrand = null }) { Text("Cancel") } }
        )
    }

    // Edit Unit Dialog
    if (editingUnit != null) {
        var name by remember { mutableStateOf(editingUnit!!.name) }
        var symbol by remember { mutableStateOf(editingUnit!!.symbol) }

        AlertDialog(
            onDismissRequest = { editingUnit = null },
            title = { Text("Edit Unit", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Unit Name") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = symbol, onValueChange = { symbol = it }, label = { Text("Symbol") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateUnit(editingUnit!!.id, name, symbol) {
                        editingUnit = null
                    }
                }, enabled = name.isNotBlank() && symbol.isNotBlank()) {
                    Text("Save")
                }
            },
            dismissButton = { OutlinedButton(onClick = { editingUnit = null }) { Text("Cancel") } }
        )
    }

    // Delete Category Dialog
    if (deletingCategory != null) {
        ConfirmDialog(
            title = "Delete Category",
            message = "Are you sure you want to delete category '${deletingCategory!!.name}'?\n\nNote: Deletion will fail if any items are assigned to this category.",
            confirmText = "DELETE",
            onConfirm = {
                val cat = deletingCategory!!
                deletingCategory = null
                viewModel.deleteCategory(cat.id)
            },
            onDismiss = { deletingCategory = null }
        )
    }

    // Delete Brand Dialog
    if (deletingBrand != null) {
        ConfirmDialog(
            title = "Delete Brand",
            message = "Are you sure you want to delete brand '${deletingBrand!!.name}'?\n\nNote: Deletion will fail if any items are assigned to this brand.",
            confirmText = "DELETE",
            onConfirm = {
                val b = deletingBrand!!
                deletingBrand = null
                viewModel.deleteBrand(b.id)
            },
            onDismiss = { deletingBrand = null }
        )
    }

    // Delete Unit Dialog
    if (deletingUnit != null) {
        ConfirmDialog(
            title = "Delete Unit",
            message = "Are you sure you want to delete unit '${deletingUnit!!.name} (${deletingUnit!!.symbol})'?\n\nNote: Deletion will fail if any items are assigned to this unit.",
            confirmText = "DELETE",
            onConfirm = {
                val u = deletingUnit!!
                deletingUnit = null
                viewModel.deleteUnit(u.id)
            },
            onDismiss = { deletingUnit = null }
        )
    }
}
