package com.abiramipaperstores.inventory.settings

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.authentication.BiometricCipherHelper
import com.abiramipaperstores.inventory.authentication.BiometricPromptManager
import com.abiramipaperstores.inventory.authentication.SessionManager
import com.abiramipaperstores.inventory.backup.CloudflareD1SyncHelper
import com.abiramipaperstores.inventory.backup.SyncEngine
import com.abiramipaperstores.inventory.models.PaperItem
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.StockLocation
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.reports.ReportExportHelper
import com.abiramipaperstores.inventory.repository.AuthRepository
import com.abiramipaperstores.inventory.repository.ItemRepository
import com.abiramipaperstores.inventory.repository.ReportRepository
import com.abiramipaperstores.inventory.repository.StockRepository
import com.abiramipaperstores.inventory.ui.theme.AppThemeSetting
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class HealthStatus(
    val isApiOnline: Boolean = true,
    val isDatabaseOnline: Boolean = true,
    val isAuthAvailable: Boolean = true,
    val lastChecked: Long = System.currentTimeMillis(),
)

enum class IntegrityCheckResult {
    PASS,
    WARNING,
    ERROR
}

data class DataIntegrityItem(
    val checkName: String,
    val description: String,
    val result: IntegrityCheckResult,
    val details: String
)

data class ReconciliationReport(
    val totalItemsChecked: Int = 0,
    val passCount: Int = 0,
    val warningCount: Int = 0,
    val errorCount: Int = 0,
    val itemsWithMismatch: List<PaperItem> = emptyList(),
    val integrityChecks: List<DataIntegrityItem> = emptyList()
)

class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val itemRepository: ItemRepository,
    private val stockRepository: StockRepository,
    private val reportRepository: ReportRepository,
    val sessionManager: SessionManager? = null,
    val currentUser: User?
) : ViewModel() {

    val themeSetting: StateFlow<AppThemeSetting> = sessionManager?.themeSetting ?: MutableStateFlow(AppThemeSetting.SYSTEM)

    private val _defaultLocation = MutableStateFlow(StockLocation.SHOP)
    val defaultLocation: StateFlow<StockLocation> = _defaultLocation.asStateFlow()

    private val _isRememberMeSettingEnabled = MutableStateFlow(sessionManager?.isRememberMeEnabled() ?: false)
    val isRememberMeSettingEnabled: StateFlow<Boolean> = _isRememberMeSettingEnabled.asStateFlow()

    private val _isBiometricSettingEnabled = MutableStateFlow(sessionManager?.isBiometricEnabled() ?: false)
    val isBiometricSettingEnabled: StateFlow<Boolean> = _isBiometricSettingEnabled.asStateFlow()

    private val _healthStatus = MutableStateFlow(HealthStatus())
    val healthStatus: StateFlow<HealthStatus> = _healthStatus.asStateFlow()

    private val _reconciliationReport = MutableStateFlow<ReconciliationReport?>(null)
    val reconciliationReport: StateFlow<ReconciliationReport?> = _reconciliationReport.asStateFlow()

    private val _isCheckingIntegrity = MutableStateFlow(value = false)
    val isCheckingIntegrity: StateFlow<Boolean> = _isCheckingIntegrity.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isRestoring = MutableStateFlow(false)
    @Suppress("unused")
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    init {
        checkBackendHealth()
    }

    fun setTheme(setting: AppThemeSetting) {
        sessionManager?.saveAppThemeSetting(setting)
    }

    fun setDefaultLocation(location: StockLocation) {
        _defaultLocation.value = location
    }

    fun toggleRememberMeSetting(enabled: Boolean) {
        _isRememberMeSettingEnabled.value = enabled
        if (!enabled) {
            sessionManager?.clearRememberedCredentials()
            _statusMessage.value = "Remember Me disabled and saved credentials cleared."
        }
    }

    fun toggleBiometricSetting(enabled: Boolean, activity: FragmentActivity? = null) {
        if (!enabled) {
            _isBiometricSettingEnabled.value = false
            sessionManager?.clearBiometricCredentials()
            _statusMessage.value = "Biometric Login disabled and local keys removed."
        } else if (activity != null) {
            enableBiometricWithPrompt(activity)
        } else {
            // Revert state if activity is missing for some reason
            _isBiometricSettingEnabled.value = sessionManager?.isBiometricEnabled() ?: false
            _statusMessage.value = "Cannot initialize biometric setup: Context error."
        }
    }

    fun enableBiometricWithPrompt(activity: FragmentActivity) {
        val user = currentUser ?: run {
            _statusMessage.value = "No active user session found."
            return
        }
        val pass = sessionManager?.getRememberedPassword().orEmpty()

        if (pass.isBlank()) {
            _statusMessage.value = "Please enable 'Remember me' on Login screen first to link credentials for Biometric sign-in."
            _isBiometricSettingEnabled.value = false
            return
        }

        try {
            val encryptCipher = BiometricCipherHelper.getEncryptCipher(user.uid)
            val cryptoObject = BiometricPrompt.CryptoObject(encryptCipher)

            BiometricPromptManager.showBiometricPrompt(
                activity = activity,
                title = "Confirm Biometric Setup",
                subtitle = "Scan your fingerprint or face to enable biometric sign-in",
                cryptoObject = cryptoObject,
                onSuccess = { result ->
                    val cipher = result.cryptoObject?.cipher
                    if (cipher != null) {
                        try {
                            val encryptedBytes = cipher.doFinal(pass.toByteArray())
                            val encryptedPassBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
                            val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

                            sessionManager?.saveBiometricCredentials(
                                email = user.email ?: user.username,
                                encryptedPass = encryptedPassBase64,
                                iv = ivBase64,
                                uid = user.uid,
                                role = user.role
                            )
                            _isBiometricSettingEnabled.value = true
                            _statusMessage.value = "Biometric Login Enabled Successfully!"
                        } catch (ex: Exception) {
                            _isBiometricSettingEnabled.value = false
                            _statusMessage.value = "Biometric encryption failed: ${ex.localizedMessage}"
                        }
                    } else {
                        _isBiometricSettingEnabled.value = false
                        _statusMessage.value = "Biometric setup failed: Secure cipher not available."
                    }
                },
                onError = { err ->
                    _isBiometricSettingEnabled.value = false
                    _statusMessage.value = err ?: "Biometric setup was cancelled."
                }
            )
        } catch (ex: Exception) {
            _isBiometricSettingEnabled.value = false
            _statusMessage.value = "Keystore Error: ${ex.localizedMessage ?: "Could not initialize secure keys."}"
        }
    }

    fun checkBackendHealth() {
        viewModelScope.launch {
            try {
                val userRes = authRepository.getCurrentUser()
                val isOnline = userRes.isSuccess
                _healthStatus.value = HealthStatus(
                    isApiOnline = isOnline,
                    isDatabaseOnline = true,
                    isAuthAvailable = isOnline,
                    lastChecked = System.currentTimeMillis()
                )
            } catch (_: Exception) {
                _healthStatus.value = HealthStatus(
                    isApiOnline = false,
                    isDatabaseOnline = true,
                    isAuthAvailable = false,
                    lastChecked = System.currentTimeMillis()
                )
            }
        }
    }

    fun runDataIntegrityCheck() {
        if (currentUser?.hasPermission(Permission.SYSTEM_SETTINGS) != true) return

        viewModelScope.launch {
            try {
                _isCheckingIntegrity.value = true
                _statusMessage.value = null

                val items = itemRepository.getAllPaperItemsFlow().firstOrNull() ?: emptyList()
                val txns = stockRepository.getAllTransactionsFlow().firstOrNull() ?: emptyList()

                val integrityItems = mutableListOf<DataIntegrityItem>()

            // 1. Check Negative Shop Stock
            val negativeShopItems = items.filter { it.shopStock < 0 }
            integrityItems.add(
                DataIntegrityItem(
                    checkName = "Shop Stock Non-Negative Check",
                    description = "Verifies no item has shop stock < 0",
                    result = if (negativeShopItems.isEmpty()) IntegrityCheckResult.PASS else IntegrityCheckResult.ERROR,
                    details = if (negativeShopItems.isEmpty()) "PASSED: All shop stocks are >= 0." else "FAILED: ${negativeShopItems.size} items have negative shop stock!"
                )
            )

            // 2. Check Negative Godown Stock
            val negativeGodownItems = items.filter { it.godownStock < 0 }
            integrityItems.add(
                DataIntegrityItem(
                    checkName = "Godown Stock Non-Negative Check",
                    description = "Verifies no item has godown stock < 0",
                    result = if (negativeGodownItems.isEmpty()) IntegrityCheckResult.PASS else IntegrityCheckResult.ERROR,
                    details = if (negativeGodownItems.isEmpty()) "PASSED: All godown stocks are >= 0." else "FAILED: ${negativeGodownItems.size} items have negative godown stock!"
                )
            )

            // 3. Check Total Stock Consistency (Total = Shop + Godown)
            val invalidTotalItems = items.filter { it.totalStock != (it.shopStock + it.godownStock) }
            integrityItems.add(
                DataIntegrityItem(
                    checkName = "Total Stock Formula Check",
                    description = "Verifies Total Stock = Shop Stock + Godown Stock",
                    result = if (invalidTotalItems.isEmpty()) IntegrityCheckResult.PASS else IntegrityCheckResult.ERROR,
                    details = if (invalidTotalItems.isEmpty()) "PASSED: Formula (Total = Shop + Godown) holds for all items." else "FAILED: Mismatch found in ${invalidTotalItems.size} items!"
                )
            )

            // 4. Duplicate Transaction Request ID Check
            val duplicateReqIds = txns.asSequence().filter { it.clientRequestId.isNotBlank() }
                .groupBy { it.clientRequestId }
                .filter { it.value.size > 1 }

            integrityItems.add(
                DataIntegrityItem(
                    checkName = "Duplicate Transaction Request ID Check",
                    description = "Verifies idempotency keys are unique",
                    result = if (duplicateReqIds.isEmpty()) IntegrityCheckResult.PASS else IntegrityCheckResult.WARNING,
                    details = if (duplicateReqIds.isEmpty()) "PASSED: Zero duplicate request IDs found." else "WARNING: Found ${duplicateReqIds.size} repeated client request IDs."
                )
            )

            // 5. Ledger Reconciliation
            val mismatches = mutableListOf<PaperItem>()
            for (item in items) {
                val itemTxns = txns.filter { (it.itemId == item.id) && !it.isReversed }
                if (itemTxns.isNotEmpty()) {
                    val latest = itemTxns.first()
                    if (latest.shopStockAfter != item.shopStock || latest.godownStockAfter != item.godownStock) {
                        mismatches.add(item)
                    }
                }
            }

            integrityItems.add(
                DataIntegrityItem(
                    checkName = "Ledger-Derived Stock Reconciliation",
                    description = "Reconciles live inventory with stock transaction ledger",
                    result = if (mismatches.isEmpty()) IntegrityCheckResult.PASS else IntegrityCheckResult.WARNING,
                    details = if (mismatches.isEmpty()) "PASSED: All item stocks match the stock ledger." else "WARNING: Stock ledger discrepancy detected for ${mismatches.size} items."
                )
            )

            val passCount = integrityItems.count { it.result == IntegrityCheckResult.PASS }
            val warnCount = integrityItems.count { it.result == IntegrityCheckResult.WARNING }
            val errCount = integrityItems.count { it.result == IntegrityCheckResult.ERROR }

            _reconciliationReport.value = ReconciliationReport(
                totalItemsChecked = items.size,
                passCount = passCount,
                warningCount = warnCount,
                errorCount = errCount,
                itemsWithMismatch = mismatches,
                integrityChecks = integrityItems
            )

            _isCheckingIntegrity.value = false
        } catch (ex: Exception) {
            _isCheckingIntegrity.value = false
            _statusMessage.value = "Integrity check failed: ${ex.localizedMessage}"
        }
      }
    }

    fun syncWithCloudflareD1() {
        viewModelScope.launch {
            _statusMessage.value = "Synchronizing data and purging deleted records from Cloudflare D1..."
            SyncEngine.triggerManualSync { success, message ->
                _statusMessage.value = if (success) "Cloudflare D1 synced successfully!" else "Cloudflare D1 sync failed: $message"
            }
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }
}
