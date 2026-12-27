package com.abiramipaperstores.inventory.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.InventoryFilter
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.StockStatus
import com.abiramipaperstores.inventory.ui.components.AppSearchBar
import com.abiramipaperstores.inventory.ui.components.EmptyStateView
import com.abiramipaperstores.inventory.ui.components.StockBadge
import com.abiramipaperstores.inventory.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryListScreen(
    viewModel: InventoryViewModel,
    onNavigateToAddItem: () -> Unit,
    onNavigateToItemDetail: (Long) -> Unit,
    onNavigateToEditItem: (Long) -> Unit,
) {
    val items by viewModel.paperItems.collectAsState()
    val searchQuery by viewModel.rawSearchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val selectedCatId by viewModel.selectedCategoryFilter.collectAsState()

    val user = viewModel.currentUser
    val canManageItems = user?.hasPermission(Permission.MANAGE_ITEMS) == true

    Scaffold(
        floatingActionButton = {
            if (canManageItems) {
                FloatingActionButton(
                    onClick = onNavigateToAddItem,
                    containerColor = NavyPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add New Paper Item")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            // Debounced Search Bar
            AppSearchBar(
                query = searchQuery,
                onQueryChange = { viewModel.onSearchQueryChange(it) },
                placeholder = "Search name, code, brand, GSM, size..."
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Main Inventory Filter Chips (ALL, SHOP, GODOWN, LOW STOCK, OUT OF STOCK)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(InventoryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { viewModel.onFilterSelect(filter) },
                        label = { Text(filter.displayName) },
                        colors = when (filter) {
                            InventoryFilter.OUT_OF_STOCK -> FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LowStockRed.copy(alpha = 0.2f),
                                selectedLabelColor = LowStockRed,
                            )
                            InventoryFilter.LOW_STOCK -> FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AmberAccent.copy(alpha = 0.2f),
                                selectedLabelColor = AmberAccent,
                            )
                            else -> FilterChipDefaults.filterChipColors()
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category Filter Chips
            if (categories.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        FilterChip(
                            selected = selectedCatId == null,
                            onClick = { viewModel.onCategorySelect(null) },
                            label = { Text("All Categories") }
                        )
                    }
                    items(categories) { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = {
                                if (selectedCatId == cat.id) viewModel.onCategorySelect(null)
                                else viewModel.onCategorySelect(cat.id)
                            },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (items.isEmpty()) {
                EmptyStateView(
                    message = "No paper items found matching your filters.",
                    icon = Icons.Default.Inventory2
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { "${it.id}_${it.code}" }) { item ->
                        PaperItemCard(
                            item = item,
                            canManageItems = canManageItems,
                            onCardClick = { onNavigateToItemDetail(item.id) },
                            onEditClick = { onNavigateToEditItem(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PaperItemCard(
    item: PaperItem,
    canManageItems: Boolean,
    onCardClick: () -> Unit,
    onEditClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = NavySecondary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = item.code,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = NavySecondary,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Stock status pill
                        val (statusText, statusColor) = when (item.stockStatus) {
                            StockStatus.IN_STOCK -> "● IN STOCK" to GodownGreen
                            StockStatus.LOW_STOCK -> "● LOW STOCK" to AmberAccent
                            StockStatus.OUT_STOCK -> "● OUT OF STOCK" to LowStockRed
                        }

                        Surface(
                            color = statusColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canManageItems) {
                        IconButton(onClick = onEditClick) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Item",
                                tint = NavyPrimary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Details",
                        tint = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Specs row: Size • GSM • Unit • Category • Brand
            val specsList = mutableListOf<String>()
            if (item.size.isNotBlank()) specsList.add(item.size)
            if (item.gsm > 0) specsList.add("${item.gsm} GSM")
            specsList.add(item.unitSymbol)
            if (item.brandName.isNotBlank() && (item.brandName != "Generic")) specsList.add("Brand: ${item.brandName}")

            Text(
                text = specsList.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.outline)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Stock breakdown (SHOP, GODOWN, and calculated TOTAL)
            StockBadge(
                shopStock = item.shopStock,
                godownStock = item.godownStock,
                unitSymbol = item.unitSymbol,
                reorderLevel = item.minimumStock
            )
        }
    }
}
