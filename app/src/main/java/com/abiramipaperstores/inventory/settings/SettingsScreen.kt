package com.abiramipaperstores.inventory.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.abiramipaperstores.inventory.R
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.ui.theme.AppThemeSetting
import com.abiramipaperstores.inventory.ui.theme.semanticColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onLogout: () -> Unit,
) {
    val context = LocalContext.current
    val user = viewModel.currentUser
    val isAdmin = user?.hasPermission(Permission.SYSTEM_SETTINGS) == true

    val themeSetting by viewModel.themeSetting.collectAsState()
    val defaultLocation by viewModel.defaultLocation.collectAsState()
    val isRememberMeSettingEnabled by viewModel.isRememberMeSettingEnabled.collectAsState()
    val isBiometricSettingEnabled by viewModel.isBiometricSettingEnabled.collectAsState()
    val healthStatus by viewModel.healthStatus.collectAsState()
    val reconciliationReport by viewModel.reconciliationReport.collectAsState()
    val isCheckingIntegrity by viewModel.isCheckingIntegrity.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    var showRestoreDialog by remember { mutableStateOf(value = false) }
    var restoreJsonText by remember { mutableStateOf("") }
    var showConfirmRestoreDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Message Snackbar/Banner
        if (statusMessage != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusMessage!!, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary))
                        IconButton(onClick = { viewModel.clearStatus() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // 1. My Profile Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(user?.fullName ?: "User Profile", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary))
                            Text("Username: ${user?.username ?: "N/A"}", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary))
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = user?.role?.name ?: "STAFF",
                                style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.semanticColors.divider)

                    val userEmail = user?.email
                    if (!userEmail.isNullOrBlank()) SettingsProfileRow("Email", userEmail)
                    val userMobile = user?.mobileNumber
                    if (!userMobile.isNullOrBlank()) SettingsProfileRow("Mobile", userMobile)
                    SettingsProfileRow("Account Status", if (user?.isActive == true) "ACTIVE" else "INACTIVE")

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedButton(
                        onClick = onLogout,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.semanticColors.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LOGOUT OF ACCOUNT")
                    }
                }
            }
        }

        // 2. Application Preferences
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Application Preferences", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.semanticColors.textPrimary)

                    Text("App Theme Mode", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.semanticColors.textPrimary))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeSetting.entries.forEach { theme ->
                            FilterChip(
                                selected = themeSetting == theme,
                                onClick = { viewModel.setTheme(theme) },
                                label = { Text(theme.displayName) }
                            )
                        }
                    }

                    Text("Default Operational Stock Location", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.semanticColors.textPrimary))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StockLocation.entries.forEach { loc ->
                            FilterChip(
                                selected = defaultLocation == loc,
                                onClick = { viewModel.setDefaultLocation(loc) },
                                label = { Text(loc.name) }
                            )
                        }
                    }
                }
            }
        }

        // Security & Authentication Preferences
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Security & Login Preferences", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.semanticColors.textPrimary)

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Remember Me", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.semanticColors.textPrimary)
                            Text("Securely save email and password locally using Android Keystore encryption", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary))
                        }
                        Switch(
                            checked = isRememberMeSettingEnabled,
                            onCheckedChange = { viewModel.toggleRememberMeSetting(it) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.semanticColors.divider)

                    val activity = context as? FragmentActivity
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric Login", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.semanticColors.textPrimary)
                            Text("Enable Fingerprint / Face authentication for fast, secure login", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary))
                        }
                        Switch(
                            checked = isBiometricSettingEnabled,
                            onCheckedChange = { viewModel.toggleBiometricSetting(it, activity) }
                        )
                    }
                }
            }
        }

        // 3. Backend & Services Health Status
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Backend & System Health Status", fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary)
                        IconButton(onClick = { viewModel.checkBackendHealth() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Check Health", tint = MaterialTheme.semanticColors.iconPrimary)
                        }
                    }

                    HealthRow("API Endpoint Status", if (healthStatus.isApiOnline) "ONLINE" else "OFFLINE", healthStatus.isApiOnline)
                    HealthRow("Database Engine", if (healthStatus.isDatabaseOnline) "ONLINE" else "OFFLINE", healthStatus.isDatabaseOnline)
                    HealthRow("Authentication Service", if (healthStatus.isAuthAvailable) "AVAILABLE" else "UNAVAILABLE", healthStatus.isAuthAvailable)
                }
            }
        }

        // 4. ADMIN ONLY: Data Integrity & Reconciliation Check
        if (isAdmin) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Database Integrity & Stock Reconciliation", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.semanticColors.textPrimary)
                        Text(
                            text = "Runs automated checks on shop stock, godown stock, total stock formulas, duplicate request IDs, and stock ledger alignment.",
                            style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary)
                        )

                        Button(
                            onClick = { viewModel.runDataIntegrityCheck() },
                            enabled = !isCheckingIntegrity,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isCheckingIntegrity) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Default.Verified, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("RUN INTEGRITY CHECK NOW")
                            }
                        }

                        if (reconciliationReport != null) {
                            val rep = reconciliationReport!!
                            HorizontalDivider(color = MaterialTheme.semanticColors.divider)
                            Text("Check Results Summary:", fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary)
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Passed Checks: ${rep.passCount}", color = MaterialTheme.semanticColors.success, fontWeight = FontWeight.Bold)
                                Text("Warnings: ${rep.warningCount}", fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary)
                                Text("Errors: ${rep.errorCount}", color = MaterialTheme.semanticColors.error, fontWeight = FontWeight.Bold)
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rep.integrityChecks.forEach { check ->
                                    IntegrityCheckResultRow(check)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cloudflare D1 Sync & Maintenance Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Cloudflare D1 Database Sync & Cleanup", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.semanticColors.textPrimary)
                    Text(
                        text = "Manually trigger synchronization to push current Firebase records and instantly purge deleted items, transactions, and records from Cloudflare D1 tables.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary)
                    )

                    Button(
                        onClick = { viewModel.syncWithCloudflareD1() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SYNC & PURGE CLOUDFLARE D1 NOW")
                    }
                }
            }
        }

        // 5. About Section
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.semanticColors.surfaceElevated),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.semanticColors.surface,
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(56.dp)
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

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("APS STOCK", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Abirami Paper Stores Inventory System", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.semanticColors.textPrimary)
                        Text("Version 1.0.0 (Production Build)", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary))
                        Text("Track • Manage • Grow", style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsProfileRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.semanticColors.textSecondary))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary))
    }
}

@Composable
fun HealthRow(label: String, status: String, isHealthy: Boolean) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textPrimary)
        Surface(
            color = if (isHealthy) MaterialTheme.semanticColors.success.copy(alpha = 0.15f) else MaterialTheme.semanticColors.error.copy(alpha = 0.15f),
            shape = RoundedCornerShape(4.dp)
        ) {
            Text(
                text = status,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (isHealthy) MaterialTheme.semanticColors.success else MaterialTheme.semanticColors.error,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun IntegrityCheckResultRow(item: DataIntegrityItem) {
    Surface(
        color = when (item.result) {
            IntegrityCheckResult.PASS -> MaterialTheme.semanticColors.success.copy(alpha = 0.1f)
            IntegrityCheckResult.WARNING -> MaterialTheme.semanticColors.surfaceElevated
            IntegrityCheckResult.ERROR -> MaterialTheme.semanticColors.error.copy(alpha = 0.1f)
        },
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(item.checkName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.textPrimary))
                Text(
                    text = item.result.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = when (item.result) {
                            IntegrityCheckResult.PASS -> MaterialTheme.semanticColors.success
                            IntegrityCheckResult.WARNING -> MaterialTheme.semanticColors.textSecondary
                            IntegrityCheckResult.ERROR -> MaterialTheme.semanticColors.error
                        }
                    )
                )
            }
            Text(item.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.semanticColors.textSecondary)
        }
    }
}
