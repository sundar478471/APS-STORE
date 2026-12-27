package com.abiramipaperstores.inventory.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abiramipaperstores.inventory.R
import com.abiramipaperstores.inventory.models.DashboardSummary
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.ui.components.RecentTxnItemCard
import com.abiramipaperstores.inventory.ui.components.SectionHeader
import com.abiramipaperstores.inventory.ui.components.StatCard
import com.abiramipaperstores.inventory.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToSale: () -> Unit,
    onNavigateToTransfer: () -> Unit,
    onNavigateToStockEntry: () -> Unit,
    onNavigateToReturn: () -> Unit,
    onNavigateToAdjustment: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onNavigateToHistory: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onNavigateToReports: () -> Unit,
    onNavigateToAddItem: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onLogout: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val user = viewModel.currentUser
    val isAdmin = user?.hasPermission(Permission.MANAGE_ITEMS) == true

    val dateStr = remember {
        val sdf = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault())
        sdf.format(Date())
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = uiState) {
            is DashboardUiState.Loading -> {
                DashboardLoadingSkeleton()
            }
            is DashboardUiState.Error -> {
                DashboardErrorView(
                    message = state.message,
                    onRetry = { viewModel.retry() },
                )
            }
            is DashboardUiState.Success -> {
                val summary = state.summary

                if (summary.totalItemTypesCount == 0) {
                    DashboardEmptyInventoryView(
                        isAdmin = isAdmin,
                        onAddItem = onNavigateToAddItem,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // 1. Header Banner
                        item {
                            DashboardHeaderCard(
                                userName = formatDisplayName(user?.fullName, user?.username, user?.email),
                                userRole = user?.role ?: UserRole.STAFF,
                                dateStr = dateStr,
                                onRefresh = { viewModel.refreshDashboard() },
                            )
                        }

                        // 2. Stock Summary Cards Grid
                        item {
                            DashboardStockSummaryGrid(summary = summary)
                        }

                        // 3. Today's Activity KPIs
                        item {
                            DashboardTodayActivityGrid(summary = summary)
                        }

                        // 4. Inventory Stock Distribution Visual
                        item {
                            StockDistributionCard(
                                shopStock = summary.totalShopStock,
                                godownStock = summary.totalGodownStock,
                            )
                        }

                        // 5. Quick Action Operations
                        item {
                            SectionHeader(title = "Quick Operations")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                QuickActionButton(
                                    title = "Sale",
                                    icon = Icons.Default.PointOfSale,
                                    color = ShopBlue,
                                    onClick = onNavigateToSale,
                                )
                                QuickActionButton(
                                    title = "Transfer",
                                    icon = Icons.AutoMirrored.Filled.CompareArrows,
                                    color = GodownGreen,
                                    onClick = onNavigateToTransfer,
                                )
                                QuickActionButton(
                                    title = "Return",
                                    icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                                    color = TotalStockPurple,
                                    onClick = onNavigateToReturn,
                                )
                                if (isAdmin) {
                                    QuickActionButton(
                                        title = "+ Stock In",
                                        icon = Icons.Default.AddBox,
                                        color = NavyPrimary,
                                        onClick = onNavigateToStockEntry,
                                    )
                                    QuickActionButton(
                                        title = "Adjustment",
                                        icon = Icons.Default.Tune,
                                        color = AmberAccent,
                                        onClick = onNavigateToAdjustment,
                                    )
                                }
                            }
                        }

                        // 6. Out of Stock Alert Banner & Section
                        if (summary.outOfStockItemCount > 0) {
                            item {
                                SectionHeader(
                                    title = "Out of Stock Items (${summary.outOfStockItemCount})",
                                    actionText = "VIEW ALL",
                                    onActionClick = onNavigateToInventory,
                                )
                            }
                            items(summary.outOfStockItems.take(3)) { item ->
                                LowStockItemRow(item = item, isOutOfStock = true, onClick = onNavigateToInventory)
                            }
                        }

                        // 7. Low Stock Alert Banner & Section
                        if (summary.lowStockItemCount > 0) {
                            item {
                                SectionHeader(
                                    title = "Low Stock Alerts (${summary.lowStockItemCount})",
                                    actionText = "VIEW ALL",
                                    onActionClick = onNavigateToInventory,
                                )
                            }
                            items(summary.lowStockItems.take(5)) { item ->
                                LowStockItemRow(item = item, isOutOfStock = false, onClick = onNavigateToInventory)
                            }
                        }

                        // 8. Recent Transactions Feed
                        item {
                            SectionHeader(
                                title = "Recent Transactions",
                                actionText = "VIEW ALL",
                                onActionClick = onNavigateToHistory,
                            )
                        }

                        if (summary.recentTransactions.isEmpty()) {
                            item {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "No stock transactions recorded yet.",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondaryLight),
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        } else {
                            items(summary.recentTransactions.take(8)) { txn ->
                                RecentTxnItemCard(txn)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardHeaderCard(
    userName: String,
    userRole: UserRole,
    dateStr: String,
    onRefresh: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = NavyPrimary),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.aps_stock_logo),
                            contentDescription = "APS Stock Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "APS STOCK",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                    )
                    Text(
                        text = "Good ${getGreeting()}, $userName",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.8f),
                        ),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(
                            text = userRole.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }

                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardStockSummaryGrid(summary: DashboardSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                title = "TOTAL ITEMS",
                value = summary.totalItemTypesCount.toString(),
                subtitle = "Active Paper SKUs",
                icon = Icons.Default.Category,
                containerColor = NavyPrimary.copy(alpha = 0.1f),
                contentColor = NavyPrimary,
                modifier = Modifier.weight(1f),
            )
            StatCard(
                title = "SHOP STOCK",
                value = String.format(Locale.getDefault(), "%,d", summary.totalShopStock),
                subtitle = "Retail Location",
                icon = Icons.Default.Store,
                containerColor = ShopBlue.copy(alpha = 0.12f),
                contentColor = ShopBlue,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                title = "GODOWN STOCK",
                value = String.format(Locale.getDefault(), "%,d", summary.totalGodownStock),
                subtitle = "Bulk Storage",
                icon = Icons.Default.Warehouse,
                containerColor = GodownGreen.copy(alpha = 0.12f),
                contentColor = GodownGreen,
                modifier = Modifier.weight(1f),
            )
            StatCard(
                title = "TOTAL STOCK",
                value = String.format(Locale.getDefault(), "%,d", summary.grandTotalStock),
                subtitle = "Shop + Godown",
                icon = Icons.Default.Inventory,
                containerColor = TotalStockPurple.copy(alpha = 0.12f),
                contentColor = TotalStockPurple,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun DashboardTodayActivityGrid(summary: DashboardSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title = "Today's Activity")

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                title = "TODAY'S STOCK IN",
                value = String.format(Locale.getDefault(), "%,d", summary.stockInTodayCount),
                subtitle = "Units Added",
                icon = Icons.Default.ArrowDownward,
                containerColor = GodownGreen.copy(alpha = 0.12f),
                contentColor = GodownGreen,
                modifier = Modifier.weight(1f),
            )
            StatCard(
                title = "TODAY'S SALES",
                value = summary.salesTodayCount.toString(),
                subtitle = "Sales Recorded",
                icon = Icons.Default.PointOfSale,
                containerColor = ShopBlue.copy(alpha = 0.12f),
                contentColor = ShopBlue,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCard(
                title = "TODAY'S TRANSFERS",
                value = summary.transfersTodayCount.toString(),
                subtitle = "Transfers Moved",
                icon = Icons.AutoMirrored.Filled.CompareArrows,
                containerColor = TotalStockPurple.copy(alpha = 0.12f),
                contentColor = TotalStockPurple,
                modifier = Modifier.weight(1f),
            )
            StatCard(
                title = "TODAY'S RETURNS",
                value = String.format(Locale.getDefault(), "%,d", summary.returnsTodayCount),
                subtitle = "Units Returned",
                icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                containerColor = AmberAccent.copy(alpha = 0.12f),
                contentColor = AmberAccent,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun StockDistributionCard(shopStock: Int, godownStock: Int) {
    val total = shopStock + godownStock
    val shopRatio = if (total > 0) shopStock.toFloat() / total else 0.5f

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Inventory Distribution", fontWeight = FontWeight.Bold)
                Text(
                    text = "Shop ${(shopRatio * 100).toInt()}% • Godown ${((1 - shopRatio) * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.outline),
                )
            }

            // Visual Progress Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(GodownGreen),
            ) {
                if (shopRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(shopRatio)
                            .background(ShopBlue),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(ShopBlue))
                    Text("SHOP: ${String.format(Locale.getDefault(), "%,d", shopStock)}", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(GodownGreen))
                    Text("GODOWN: ${String.format(Locale.getDefault(), "%,d", godownStock)}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun LowStockItemRow(item: PaperItem, isOutOfStock: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isOutOfStock) LowStockRed.copy(alpha = 0.08f) else AmberAccent.copy(alpha = 0.08f)
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (isOutOfStock) Icons.Default.ErrorOutline else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isOutOfStock) LowStockRed else AmberAccent,
                modifier = Modifier.size(24.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(item.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (isOutOfStock) "OUT OF STOCK" else "Min: ${item.minimumStock}",
                        fontWeight = FontWeight.Bold,
                        color = if (isOutOfStock) LowStockRed else AmberAccent,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "Shop: ${item.shopStock} • Godown: ${item.godownStock} • Total: ${item.totalStock} ${item.unitSymbol}",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondaryLight)
                )
            }
        }
    }
}

@Composable
fun QuickActionButton(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Surface(
            color = color.copy(alpha = 0.12f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = color,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = TextPrimaryLight
            )
        )
    }
}

@Composable
fun DashboardLoadingSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {}
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.weight(1f).height(80.dp)) {}
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.weight(1f).height(80.dp)) {}
        }
    }
}

@Composable
fun DashboardEmptyInventoryView(isAdmin: Boolean, onAddItem: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Inventory,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Paper Inventory Available",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "The inventory master is currently empty. Add paper items to view shop & godown dashboard analytics.",
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.outline)
        )
        if (isAdmin) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onAddItem,
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("ADD PAPER ITEM")
            }
        }
    }
}

@Composable
fun DashboardErrorView(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Unable to load dashboard",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.outline)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onRetry) {
            Text("RETRY")
        }
    }
}

private fun formatDisplayName(fullName: String?, username: String?, email: String?): String {
    val name = fullName?.trim().orEmpty()
    if (name.isNotBlank() && !name.contains("@")) {
        return name.capitalizeWords()
    }
    val uname = username?.trim().orEmpty()
    if (uname.isNotBlank() && !uname.contains("@")) {
        return uname.capitalizeWords()
    }
    val em = email?.trim().orEmpty()
    if (em.isNotBlank() && em.contains("@")) {
        val prefix = em.substringBefore("@").replace(".", " ")
        if (prefix.isNotBlank()) {
            return prefix.capitalizeWords()
        }
    }
    return "User"
}

private fun String.capitalizeWords(): String {
    return split(" ").joinToString(" ") { word ->
        word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}

private fun getGreeting(): String {
    return when (Calendar.getInstance()[Calendar.HOUR_OF_DAY]) {
        in 0..11 -> "Morning"
        in 12..16 -> "Afternoon"
        else -> "Evening"
    }
}
