package com.abiramipaperstores.inventory.navigation

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.abiramipaperstores.inventory.R
import com.abiramipaperstores.inventory.authentication.*
import com.abiramipaperstores.inventory.dashboard.DashboardScreen
import com.abiramipaperstores.inventory.dashboard.DashboardViewModel
import com.abiramipaperstores.inventory.inventory.InventoryListScreen
import com.abiramipaperstores.inventory.inventory.InventoryViewModel
import com.abiramipaperstores.inventory.items.*
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.reports.ReportsScreen
import com.abiramipaperstores.inventory.reports.ReportsViewModel
import com.abiramipaperstores.inventory.registers.*
import com.abiramipaperstores.inventory.repository.*
import com.abiramipaperstores.inventory.settings.SettingsScreen
import com.abiramipaperstores.inventory.settings.SettingsViewModel
import com.abiramipaperstores.inventory.sharedboard.SharedBoardScreen
import com.abiramipaperstores.inventory.transactions.*
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import com.abiramipaperstores.inventory.users.StaffManagementScreen
import com.abiramipaperstores.inventory.users.StaffViewModel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun DrawerSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation(
    authRepository: AuthRepository,
    itemRepository: ItemRepository,
    stockRepository: StockRepository,
    reportRepository: ReportRepository,
    userRepository: UserRepository,
    loginViewModel: LoginViewModel,
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val currentUser by loginViewModel.sessionManager.currentUser.collectAsState()
    val sessionExpired by loginViewModel.sessionManager.sessionExpiredEvent.collectAsState()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isLoggedIn = currentUser != null
    val user = currentUser
    val isAdmin = user?.role == UserRole.ADMIN

    // Auth routes where TopBar & Drawer should be hidden
    val isAuthRoute = (currentRoute == null) ||
            (currentRoute == NavRoute.Splash.route) ||
            (currentRoute == NavRoute.Login.route) ||
            (currentRoute == NavRoute.ForgotPassword.route)

    val performLogout: () -> Unit = {
        loginViewModel.logout()
        loginViewModel.sessionManager.resetSessionExpiredEvent()
        loginViewModel.resetState()
        navController.navigate(NavRoute.Login.route) {
            popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
        }
    }

    // Auto-logout trigger if token expires
    LaunchedEffect(sessionExpired) {
        if (sessionExpired) {
            performLogout()
        }
    }

    LaunchedEffect(isLoggedIn, currentRoute) {
        if (isLoggedIn && currentRoute == NavRoute.Dashboard.route) {
            drawerState.close()
        }
    }

    val initialStartDestination = NavRoute.Splash.route

    val context = LocalContext.current
    val activity = context as? Activity
    val targetItemId = activity?.intent?.getLongExtra("target_item_id", 0L) ?: 0L

    LaunchedEffect(targetItemId) {
        if (targetItemId > 0L && loginViewModel.sessionManager.isLoggedIn()) {
            navController.navigate(NavRoute.ItemDetail.createRoute(targetItemId))
            activity?.intent?.removeExtra("target_item_id")
        }
    }

    val items by (if (isLoggedIn) {
        itemRepository.getAllPaperItemsFlow()
    } else {
        flowOf(emptyList())
    }).collectAsState(initial = emptyList())
    val transactions by (if (isLoggedIn) {
        stockRepository.getAllTransactionsFlow()
    } else {
        flowOf(emptyList())
    }).collectAsState(initial = emptyList())

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isAuthRoute && isLoggedIn,
        drawerContent = {
            if (!isAuthRoute && isLoggedIn) {
                ModalDrawerSheet {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NavyPrimary)
                                .padding(20.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = Color.White,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.aps_stock_logo),
                                            contentDescription = "APS Stock Logo",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column {
                                    Text(
                                        text = "APS STOCK",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                    )
                                    Text(
                                        text = "${user?.fullName ?: "User"} • ${user?.role?.name ?: "STAFF"}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // MAIN
                        DrawerSectionHeader("MAIN")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                            label = { Text("Dashboard") },
                            selected = currentRoute == NavRoute.Dashboard.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.Dashboard.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )

                        // INVENTORY
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("INVENTORY")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Inventory, contentDescription = null) },
                            label = { Text("Paper Inventory Stock") },
                            selected = currentRoute == NavRoute.InventoryList.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.InventoryList.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                            label = { Text("Total Register") },
                            selected = currentRoute == NavRoute.TotalRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.TotalRegister.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
                            label = { Text("Low Stock") },
                            selected = currentRoute == NavRoute.LowStock.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.LowStock.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Store, contentDescription = null) },
                            label = { Text("Shop Stock") },
                            selected = currentRoute == NavRoute.ShopStock.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.ShopStock.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Warehouse, contentDescription = null) },
                            label = { Text("Godown Stock") },
                            selected = currentRoute == NavRoute.GodownStock.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.GodownStock.route)
                            }
                        )

                        // SALES
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("SALES")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.PointOfSale, contentDescription = null) },
                            label = { Text("Record Sale") },
                            selected = currentRoute == NavRoute.RecordSale.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.RecordSale.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Receipt, contentDescription = null) },
                            label = { Text("Sale Register") },
                            selected = currentRoute == NavRoute.SaleRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.SaleRegister.route)
                            }
                        )

                        // TRANSFER
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("TRANSFER")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null) },
                            label = { Text("Godown → Shop Transfer") },
                            selected = currentRoute == NavRoute.TransferStock.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.TransferStock.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                            label = { Text("Transfer Register") },
                            selected = currentRoute == NavRoute.TransferRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.TransferRegister.route)
                            }
                        )

                        // RETURN
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("RETURN")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null) },
                            label = { Text("Record Return") },
                            selected = currentRoute == NavRoute.RecordReturn.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.RecordReturn.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.AssignmentReturned, contentDescription = null) },
                            label = { Text("Return Register") },
                            selected = currentRoute == NavRoute.ReturnRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.ReturnRegister.route)
                            }
                        )

                        // HISTORY
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("HISTORY")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null) },
                            label = { Text("Stock Ledger History") },
                            selected = currentRoute == NavRoute.TransactionHistory.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.TransactionHistory.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Receipt, contentDescription = null) },
                            label = { Text("Stock Register") },
                            selected = currentRoute == NavRoute.StockRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.StockRegister.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                            label = { Text("Adjustment Register") },
                            selected = currentRoute == NavRoute.AdjustmentRegister.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.AdjustmentRegister.route)
                            }
                        )

                        // REPORTING
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("REPORTING")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                            label = { Text("Reports & Analytics") },
                            selected = currentRoute == NavRoute.Reports.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.Reports.route)
                            }
                        )

                        // MANAGEMENT
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("MANAGEMENT")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            label = { Text("Settings & Profile") },
                            selected = currentRoute == NavRoute.Settings.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.Settings.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.CloudSync, contentDescription = null) },
                            label = { Text("Live Shared Cloud Board") },
                            selected = currentRoute == NavRoute.SharedBoard.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.SharedBoard.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.AddBox, contentDescription = null) },
                            label = { Text("Stock Entry (New Stock)") },
                            selected = currentRoute == NavRoute.StockEntry.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.StockEntry.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Build, contentDescription = null) },
                            label = { Text("Stock Adjustment") },
                            selected = currentRoute == NavRoute.StockAdjustment.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.StockAdjustment.route)
                            }
                        )
                        NavigationDrawerItem(
                            icon = { Icon(Icons.Default.Category, contentDescription = null) },
                            label = { Text("Categories, Brands & Units") },
                            selected = currentRoute == NavRoute.CategoriesAndBrands.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(NavRoute.CategoriesAndBrands.route)
                            }
                        )

                        // ADMINISTRATION (Admin Only)
                        if (isAdmin) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DrawerSectionHeader("ADMINISTRATION")
                            NavigationDrawerItem(
                                icon = { Icon(Icons.Default.People, contentDescription = null) },
                                label = { Text("Staff Management") },
                                selected = currentRoute == NavRoute.StaffManagement.route,
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    navController.navigate(NavRoute.StaffManagement.route)
                                }
                            )
                        }

                        // ACCOUNT
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DrawerSectionHeader("ACCOUNT")
                        NavigationDrawerItem(
                            icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            label = { Text("Logout", color = MaterialTheme.colorScheme.error) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                performLogout()
                            }
                        )
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                if (!isAuthRoute && isLoggedIn) {
                    TopAppBar(
                        title = {
                            Text(
                                text = when (currentRoute) {
                                    NavRoute.Dashboard.route -> "Dashboard"
                                    NavRoute.InventoryList.route -> "Paper Inventory"
                                    NavRoute.TotalRegister.route -> "Total Register"
                                    NavRoute.LowStock.route -> "Low Stock Register"
                                    NavRoute.ShopStock.route -> "Shop Stock Register"
                                    NavRoute.GodownStock.route -> "Godown Stock Register"
                                    NavRoute.RecordSale.route -> "Record Sale"
                                    NavRoute.SaleRegister.route -> "Sale Register"
                                    NavRoute.TransferStock.route -> "Godown → Shop Transfer"
                                    NavRoute.TransferRegister.route -> "Transfer Register"
                                    NavRoute.RecordReturn.route -> "Record Return"
                                    NavRoute.ReturnRegister.route -> "Return Register"
                                    NavRoute.TransactionHistory.route -> "Stock Ledger"
                                    NavRoute.StockRegister.route -> "Stock Register"
                                    NavRoute.AdjustmentRegister.route -> "Adjustment Register"
                                    NavRoute.Reports.route -> "Stock Reports"
                                    NavRoute.StockEntry.route -> "Stock Entry"
                                    NavRoute.StockAdjustment.route -> "Stock Adjustment"
                                    NavRoute.CategoriesAndBrands.route -> "Master Categories & Brands"
                                    NavRoute.StaffManagement.route -> "Staff Management"
                                    NavRoute.Settings.route -> "Settings & Profile"
                                    NavRoute.SharedBoard.route -> "Live Shared Cloud Board"
                                    else -> "APS STOCK"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "Menu")
                            }
                        },
                        actions = {
                            IconButton(onClick = { /* Realtime Firestore active */ }) {
                                Icon(
                                    Icons.Default.CloudDone,
                                    contentDescription = "Cloud Firestore Realtime Active",
                                    tint = Color(0xFF2E7D32)
                                )
                            }
                            IconButton(
                                onClick = { performLogout() },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout")
                            }
                        },
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = initialStartDestination,
                modifier = Modifier.padding(if (!isAuthRoute && isLoggedIn) innerPadding else PaddingValues(0.dp))
            ) {
                composable(NavRoute.Splash.route) {
                    SplashScreen(
                        sessionManager = loginViewModel.sessionManager,
                        onNavigateToDashboard = {
                            scope.launch { drawerState.close() }
                            navController.navigate(NavRoute.Dashboard.route) {
                                popUpTo(NavRoute.Splash.route) { inclusive = true }
                            }
                        },
                        onNavigateToLogin = {
                            loginViewModel.resetState()
                            navController.navigate(NavRoute.Login.route) {
                                popUpTo(NavRoute.Splash.route) { inclusive = true }
                            }
                        },
                    )
                }

                composable(NavRoute.Login.route) {
                    LoginScreen(
                        viewModel = loginViewModel,
                        onLoginSuccess = {
                            scope.launch { drawerState.close() }
                            navController.navigate(NavRoute.Dashboard.route) {
                                popUpTo(NavRoute.Login.route) { inclusive = true }
                            }
                        },
                        onNavigateToForgotPassword = {
                            navController.navigate(NavRoute.ForgotPassword.route)
                        }
                    )
                }

                composable(NavRoute.ForgotPassword.route) {
                    val forgotPassVm = remember { ForgotPasswordViewModel() }
                    ForgotPasswordScreen(
                        viewModel = forgotPassVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(NavRoute.Dashboard.route) {
                    val dashboardVm = remember { DashboardViewModel(reportRepository, user) }
                    DashboardScreen(
                        viewModel = dashboardVm,
                        onNavigateToSale = { navController.navigate(NavRoute.RecordSale.route) },
                        onNavigateToTransfer = { navController.navigate(NavRoute.TransferStock.route) },
                        onNavigateToStockEntry = {
                            if (user?.hasPermission(Permission.STOCK_ENTRY) == true) {
                                navController.navigate(NavRoute.StockEntry.route)
                            }
                        },
                        onNavigateToReturn = { navController.navigate(NavRoute.RecordReturn.route) },
                        onNavigateToAdjustment = {
                            if (user?.hasPermission(Permission.STOCK_ADJUSTMENT) == true) {
                                navController.navigate(NavRoute.StockAdjustment.route)
                            }
                        },
                        onNavigateToInventory = { navController.navigate(NavRoute.InventoryList.route) },
                        onNavigateToHistory = { navController.navigate(NavRoute.TransactionHistory.route) },
                        onNavigateToReports = { navController.navigate(NavRoute.Reports.route) },
                        onNavigateToAddItem = { navController.navigate(NavRoute.AddItem.route) },
                        onLogout = {
                            performLogout()
                        }
                    )
                }

                composable(NavRoute.InventoryList.route) {
                    val inventoryVm = remember { InventoryViewModel(itemRepository, user) }
                    InventoryListScreen(
                        viewModel = inventoryVm,
                        onNavigateToAddItem = {
                            if (user?.hasPermission(Permission.MANAGE_ITEMS) == true) {
                                navController.navigate(NavRoute.AddItem.route)
                            }
                        },
                        onNavigateToItemDetail = { id ->
                            navController.navigate(NavRoute.ItemDetail.createRoute(id))
                        },
                        onNavigateToEditItem = { id ->
                            if (user?.hasPermission(Permission.MANAGE_ITEMS) == true) {
                                navController.navigate(NavRoute.EditItem.createRoute(id))
                            }
                        }
                    )
                }

                composable(NavRoute.TotalRegister.route) {
                    TotalRegisterScreen(
                        items = items,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onNavigateToItemDetail = { id -> navController.navigate(NavRoute.ItemDetail.createRoute(id)) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.SaleRegister.route) {
                    SaleRegisterScreen(
                        transactions = transactions,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.ReturnRegister.route) {
                    ReturnRegisterScreen(
                        transactions = transactions,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.TransferRegister.route) {
                    TransferRegisterScreen(
                        transactions = transactions,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.StockRegister.route) {
                    StockRegisterScreen(
                        transactions = transactions,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.AdjustmentRegister.route) {
                    AdjustmentRegisterScreen(
                        transactions = transactions,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.LowStock.route) {
                    LowStockScreen(
                        items = items,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onNavigateToItemDetail = { id -> navController.navigate(NavRoute.ItemDetail.createRoute(id)) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.ShopStock.route) {
                    ShopStockScreen(
                        items = items,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onNavigateToItemDetail = { id -> navController.navigate(NavRoute.ItemDetail.createRoute(id)) },
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(NavRoute.GodownStock.route) {
                    GodownStockScreen(
                        items = items,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onNavigateToItemDetail = { id -> navController.navigate(NavRoute.ItemDetail.createRoute(id)) },
                        onBack = { navController.popBackStack() }
                    )
                }

                // Item Detail Screen
                composable(
                    route = NavRoute.ItemDetail.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val itemVm = remember { ItemViewModel(itemRepository, user) }
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    ItemDetailScreen(
                        itemId = itemId,
                        viewModel = itemVm,
                        txnViewModel = txnVm,
                        currentUser = user,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToEdit = { id -> navController.navigate(NavRoute.EditItem.createRoute(id)) },
                        onNavigateToOpeningStock = { id -> navController.navigate(NavRoute.OpeningStock.createRoute(id)) },
                        onNavigateToStockEntry = { id -> navController.navigate(NavRoute.StockEntry.createRoute(id)) },
                        onNavigateToTransfer = { id -> navController.navigate(NavRoute.TransferStock.createRoute(id)) },
                        onNavigateToSale = { id -> navController.navigate(NavRoute.RecordSale.createRoute(id)) },
                        onNavigateToReturn = { id -> navController.navigate(NavRoute.RecordReturn.createRoute(id)) },
                        onNavigateToAdjustment = { id -> navController.navigate(NavRoute.StockAdjustment.createRoute(id)) },
                        onNavigateToStockHistory = { id -> navController.navigate(NavRoute.TransactionHistory.createRoute(id)) }
                    )
                }

                // ADMIN ONLY: Opening Stock
                composable(
                    route = NavRoute.OpeningStock.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                ) { backStackEntry ->
                    if (user?.hasPermission(Permission.MANAGE_ITEMS) != true) {
                        UnauthorizedScreen(onBack = { navController.popBackStack() })
                    } else {
                        val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                        val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                        OpeningStockScreen(
                            itemId = itemId,
                            viewModel = txnVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }

                // ADMIN ONLY ROUTE GUARD: Add Item
                composable(NavRoute.AddItem.route) {
                    if (user?.hasPermission(Permission.MANAGE_ITEMS) != true) {
                        UnauthorizedScreen(onBack = { navController.popBackStack() })
                    } else {
                        val itemVm = remember { ItemViewModel(itemRepository, user) }
                        AddItemScreen(
                            viewModel = itemVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }

                // ADMIN ONLY ROUTE GUARD: Edit Item
                composable(
                    route = NavRoute.EditItem.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                ) { backStackEntry ->
                    if (user?.hasPermission(Permission.MANAGE_ITEMS) != true) {
                        UnauthorizedScreen(onBack = { navController.popBackStack() })
                    } else {
                        val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                        val itemVm = remember { ItemViewModel(itemRepository, user) }
                        EditItemScreen(
                            itemId = itemId,
                            viewModel = itemVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }

                // ADMIN ONLY ROUTE GUARD: Categories and Brands
                composable(NavRoute.CategoriesAndBrands.route) {
                    if (user?.hasPermission(Permission.MANAGE_CATEGORIES_BRANDS) != true) {
                        UnauthorizedScreen(onBack = { navController.popBackStack() })
                    } else {
                        val itemVm = remember { ItemViewModel(itemRepository, user) }
                        CategoryBrandUnitScreen(
                            viewModel = itemVm,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }

                composable(
                    route = NavRoute.RecordSale.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    RecordSaleScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = NavRoute.TransferStock.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    TransferStockScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = NavRoute.RecordReturn.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    RecordReturnScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = NavRoute.StockEntry.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    StockEntryScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = NavRoute.StockAdjustment.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    StockAdjustmentScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = NavRoute.TransactionHistory.route,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType; defaultValue = 0L })
                ) { backStackEntry ->
                    val itemId = backStackEntry.arguments?.getLong("itemId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    TransactionHistoryScreen(
                        viewModel = txnVm,
                        preSelectedItemId = if (itemId != 0L) itemId else null,
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToDetail = { id -> navController.navigate(NavRoute.TransactionDetail.createRoute(id)) }
                    )
                }

                composable(
                    route = NavRoute.TransactionDetail.route,
                    arguments = listOf(navArgument("txnId") { type = NavType.LongType })
                ) { backStackEntry ->
                    val txnId = backStackEntry.arguments?.getLong("txnId") ?: 0L
                    val txnVm = remember { TransactionViewModel(stockRepository, itemRepository, user) }
                    TransactionDetailScreen(
                        txnId = txnId,
                        viewModel = txnVm,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }

                composable(NavRoute.Reports.route) {
                    val reportsVm = remember { ReportsViewModel(itemRepository, stockRepository, user) }
                    ReportsScreen(
                        viewModel = reportsVm,
                        stockRepository = stockRepository,
                        currentUser = user,
                        onNavigateToTransactionDetail = { id -> navController.navigate(NavRoute.TransactionDetail.createRoute(id)) }
                    )
                }

                composable(NavRoute.Settings.route) {
                    val settingsVm = remember { SettingsViewModel(authRepository, itemRepository, stockRepository, reportRepository, loginViewModel.sessionManager, user) }
                    SettingsScreen(
                        viewModel = settingsVm,
                        onLogout = {
                            performLogout()
                        }
                    )
                }

                composable(NavRoute.SharedBoard.route) {
                    SharedBoardScreen()
                }

                // ADMIN ONLY ROUTE GUARD: Staff Management
                composable(NavRoute.StaffManagement.route) {
                    if (user?.hasPermission(Permission.MANAGE_STAFF) != true) {
                        UnauthorizedScreen(onBack = { navController.popBackStack() })
                    } else {
                        val staffVm = remember { StaffViewModel(userRepository, user) }
                        StaffManagementScreen(viewModel = staffVm)
                    }
                }
            }
        }
    }
}

@Composable
fun UnauthorizedScreen(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "Access Denied",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Access Denied",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "You do not have Administrator permissions to access this screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onBack) {
                Text("Go Back")
            }
        }
    }
}
