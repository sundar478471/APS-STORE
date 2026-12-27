package com.abiramipaperstores.inventory.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.models.StockTransaction
import com.abiramipaperstores.inventory.ui.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SearchableDropdown(
    items: List<T>,
    selectedItem: T?,
    itemLabel: (T) -> String,
    onItemSelected: (T?) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    allowNone: Boolean = false,
    noneLabel: String = "None",
    placeholder: String = "Search or select..."
) {
    var expanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val currentSelectedText = selectedItem?.let { itemLabel(it) } ?: ""
    val textValue = if (expanded) searchQuery else currentSelectedText

    val filteredItems = remember(items, searchQuery) {
        if (searchQuery.isBlank() || searchQuery == currentSelectedText) items
        else items.filter { itemLabel(it).contains(searchQuery.trim(), ignoreCase = true) }
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { isExpanding ->
            expanded = isExpanding
            if (isExpanding) {
                searchQuery = currentSelectedText
                keyboardController?.show()
            } else {
                searchQuery = ""
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = textValue,
            onValueChange = { newValue ->
                searchQuery = newValue
                if (!expanded) {
                    expanded = true
                }
                keyboardController?.show()
            },
            readOnly = false,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectedItem != null || searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            onItemSelected(null)
                            expanded = false
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                        }
                    }
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                .fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { 
                expanded = false
                searchQuery = ""
                focusManager.clearFocus()
                keyboardController?.hide()
            },
            modifier = Modifier.widthIn(min = 280.dp)
        ) {
            if (allowNone) {
                DropdownMenuItem(
                    text = { Text(noneLabel, fontWeight = FontWeight.Bold) },
                    onClick = {
                        onItemSelected(null)
                        expanded = false
                        searchQuery = ""
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                )
            }

            if (filteredItems.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No matching results", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    onClick = {},
                    enabled = false
                )
            } else {
                filteredItems.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(itemLabel(item)) },
                        onClick = {
                            onItemSelected(item)
                            searchQuery = itemLabel(item)
                            expanded = false
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun StockBadge(
    shopStock: Int,
    godownStock: Int,
    unitSymbol: String,
    modifier: Modifier = Modifier,
    reorderLevel: Int = 10,
) {
    val totalStock = shopStock + godownStock
    val isLow = totalStock <= reorderLevel

    Column(modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shop Stock
            Surface(
                color = ShopBlue.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "SHOP: $shopStock $unitSymbol",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = ShopBlue,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            // Godown Stock
            Surface(
                color = GodownGreen.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "GODOWN: $godownStock $unitSymbol",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = GodownGreen,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Total Stock Badge (Calculated, read-only)
            Surface(
                color = TotalStockPurple.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "TOTAL: $totalStock $unitSymbol",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = TotalStockPurple,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            if (isLow) {
                Surface(
                    color = LowStockRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "LOW STOCK",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = LowStockRed,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StatCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(color = contentColor.copy(alpha = 0.8f))
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = contentColor.copy(alpha = 0.7f))
                )
            }
        }
    }
}

@Suppress("unused")
@Composable
fun LocationStockChip(location: StockLocation) {
    val color = if (location == StockLocation.SHOP) ShopBlue else GodownGreen
    Surface(
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            text = location.name,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Bold
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun AppSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search items by code or name...",
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { 
                    onQueryChange("")
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun SectionHeader(
    title: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = NavyPrimary
            )
        )
        if ((actionText != null) && (onActionClick != null)) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge.copy(color = NavySecondary)
                )
            }
        }
    }
}

@Composable
fun RecentTxnItemCard(txn: StockTransaction) {
    val sdf = SimpleDateFormat("dd-MM-yyyy HH:mm:ss", Locale.getDefault())
    val formattedTime = sdf.format(Date(txn.timestamp))

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (txn.isReversed) MaterialTheme.semanticColors.error.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (txn.isReversed) Icons.AutoMirrored.Filled.Undo else Icons.Default.Receipt,
                        contentDescription = null,
                        tint = if (txn.isReversed) MaterialTheme.semanticColors.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.semanticColors.textSecondary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = txn.itemName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary)
                    )
                    Text(
                        text = "${txn.quantity} units",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${txn.transactionCode} • ${txn.transactionType.displayName}",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary)
                )
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "Confirm",
    dismissText: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(confirmText)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(dismissText)
            }
        }
    )
}

@Composable
fun EmptyStateView(
    message: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.outline)
        )
    }
}
