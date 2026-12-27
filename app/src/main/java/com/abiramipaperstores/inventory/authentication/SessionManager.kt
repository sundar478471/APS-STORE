package com.abiramipaperstores.inventory.authentication

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.ui.theme.AppThemeSetting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionManager(context: Context) {

    private val prefs: SharedPreferences = createEncryptedSharedPreferences(context)

    private val _currentUser = MutableStateFlow(loadUserFromPrefs())
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _authenticationState = MutableStateFlow(determineInitialAuthState())
    val authenticationState: StateFlow<AuthenticationState> = _authenticationState.asStateFlow()

    private val _sessionExpiredEvent = MutableStateFlow(value = false)
    val sessionExpiredEvent: StateFlow<Boolean> = _sessionExpiredEvent.asStateFlow()

    private val _themeSetting = MutableStateFlow(getAppThemeSetting())
    val themeSetting: StateFlow<AppThemeSetting> = _themeSetting.asStateFlow()

    private fun determineInitialAuthState(): AuthenticationState {
        val user = loadUserFromPrefs()
        if (user != null) {
            return AuthenticationState.AUTHENTICATED
        }
        val bioEnabled = prefs.getBoolean("biometric_enabled", false)
        val bioEmail = prefs.getString("biometric_bound_email", "").orEmpty()
        return if (bioEnabled && bioEmail.isNotBlank()) {
            AuthenticationState.BIOMETRIC_ENROLLED
        } else {
            AuthenticationState.UNAUTHENTICATED
        }
    }

    fun getAppThemeSetting(): AppThemeSetting {
        val str = prefs.getString("app_theme_setting", AppThemeSetting.SYSTEM.name) ?: AppThemeSetting.SYSTEM.name
        return try { AppThemeSetting.valueOf(str) } catch (_: Exception) { AppThemeSetting.SYSTEM }
    }

    fun saveAppThemeSetting(setting: AppThemeSetting) {
        prefs.edit().putString("app_theme_setting", setting.name).apply()
        _themeSetting.value = setting
    }

    private fun createEncryptedSharedPreferences(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                "abirami_secure_session_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (_: Exception) {
            // Fallback to standard private shared preferences if KeyStore is unavailable
            context.getSharedPreferences("abirami_fallback_session_prefs", Context.MODE_PRIVATE)
        }
    }

    fun saveUserSession(user: User, token: String? = null, tokenExpiryTimestamp: Long = 0L) {
        prefs.edit().apply {
            putLong("user_id", user.id)
            putString("username", user.username)
            putString("email", user.email ?: "")
            putString("full_name", user.fullName)
            putString("role", user.role.name)
            putBoolean("is_active", user.isActive)
            if (!token.isNullOrBlank()) {
                putString("auth_token", token)
            }
            putLong("token_expiry", tokenExpiryTimestamp)
            apply()
        }

        val updatedUser = user.copy(
            token = token ?: prefs.getString("auth_token", null),
            tokenExpiryTimestamp = if (tokenExpiryTimestamp > 0) tokenExpiryTimestamp else prefs.getLong("token_expiry", 0L),
        )
        _currentUser.value = updatedUser
        _sessionExpiredEvent.value = false
        _authenticationState.value = AuthenticationState.AUTHENTICATED
    }

    @Suppress("unused")
    fun getAuthToken(): String? {
        return prefs.getString("auth_token", null)
    }

    fun clearSession() {
        val remEnabled = isRememberMeEnabled()
        val remEmail = getRememberedEmail()
        val remPass = getRememberedPassword()

        val bioEnabled = isBiometricEnabled()
        val bioEmail = getBiometricBoundEmail()
        val bioPass = getBiometricBoundPassword()
        val bioIv = getBiometricIv()
        val bioUid = getBiometricBoundUid()
        val bioRole = getBiometricBoundRole()

        prefs.edit().apply {
            remove("user_id")
            remove("username")
            remove("email")
            remove("full_name")
            remove("role")
            remove("is_active")
            remove("auth_token")
            remove("token_expiry")

            if (remEnabled && !bioEnabled) {
                putBoolean("remember_me_enabled", true)
                putString("remembered_email", remEmail)
                putString("remembered_password", remPass)
            } else {
                remove("remember_me_enabled")
                remove("remembered_email")
                remove("remembered_password")
            }

            if (bioEnabled) {
                putBoolean("biometric_enabled", true)
                putString("biometric_bound_email", bioEmail)
                putString("biometric_bound_password", bioPass)
                putString("biometric_iv", bioIv)
                putString("biometric_bound_uid", bioUid)
                putString("biometric_bound_role", bioRole.name)
            } else {
                remove("biometric_enabled")
                remove("biometric_bound_email")
                remove("biometric_bound_password")
                remove("biometric_iv")
                remove("biometric_bound_uid")
                remove("biometric_bound_role")
            }
            apply()
        }

        _currentUser.value = null
        _authenticationState.value = if (bioEnabled && bioEmail.isNotBlank()) {
            AuthenticationState.BIOMETRIC_ENROLLED
        } else {
            AuthenticationState.LOGGED_OUT
        }
    }

    // REMEMBER ME SECURE METHODS
    fun isRememberMeEnabled(): Boolean = prefs.getBoolean("remember_me_enabled", false)

    fun getRememberedEmail(): String = prefs.getString("remembered_email", "").orEmpty()

    fun getRememberedPassword(): String = prefs.getString("remembered_password", "").orEmpty()

    fun saveRememberedCredentials(email: String, pass: String) {
        if (isBiometricEnabled()) {
            // Do not store plaintext remembered credentials if biometric is enabled
            clearRememberedCredentials()
            return
        }
        prefs.edit().apply {
            putBoolean("remember_me_enabled", true)
            putString("remembered_email", email.trim().lowercase())
            putString("remembered_password", pass)
            apply()
        }
    }

    fun clearRememberedCredentials() {
        prefs.edit().apply {
            putBoolean("remember_me_enabled", false)
            remove("remembered_email")
            remove("remembered_password")
            apply()
        }
    }

    // BIOMETRIC SECURE METHODS
    fun isBiometricEnabled(): Boolean = prefs.getBoolean("biometric_enabled", false)

    fun getBiometricBoundEmail(): String = prefs.getString("biometric_bound_email", "").orEmpty()

    fun getBiometricBoundPassword(): String = prefs.getString("biometric_bound_password", "").orEmpty()

    fun getBiometricIv(): String = prefs.getString("biometric_iv", "").orEmpty()

    fun getBiometricBoundUid(): String = prefs.getString("biometric_bound_uid", "").orEmpty()

    fun getBiometricBoundRole(): UserRole {
        val roleStr = prefs.getString("biometric_bound_role", UserRole.STAFF.name) ?: UserRole.STAFF.name
        return try { UserRole.valueOf(roleStr) } catch (_: Exception) { UserRole.STAFF }
    }

    fun saveBiometricCredentials(email: String, encryptedPass: String, iv: String, uid: String, role: UserRole) {
        prefs.edit().apply {
            putBoolean("biometric_enabled", true)
            putString("biometric_bound_email", email.trim().lowercase())
            putString("biometric_bound_password", encryptedPass)
            putString("biometric_iv", iv)
            putString("biometric_bound_uid", uid)
            putString("biometric_bound_role", role.name)
            // Once biometric is enabled, do not store or show remembered user id and password in plaintext
            putBoolean("remember_me_enabled", false)
            remove("remembered_email")
            remove("remembered_password")
            apply()
        }
        if (_currentUser.value != null) {
            _authenticationState.value = AuthenticationState.AUTHENTICATED
        } else {
            _authenticationState.value = AuthenticationState.BIOMETRIC_ENROLLED
        }
    }

    fun clearBiometricCredentials() {
        val uid = getBiometricBoundUid()
        if (uid.isNotBlank()) {
            BiometricCipherHelper.deleteKey(uid)
        }
        
        prefs.edit().apply {
            putBoolean("biometric_enabled", false)
            remove("biometric_bound_email")
            remove("biometric_bound_password")
            remove("biometric_iv")
            remove("biometric_bound_uid")
            remove("biometric_bound_role")
            apply()
        }

        if (_currentUser.value == null) {
            _authenticationState.value = AuthenticationState.LOGGED_OUT
        }
    }

    @Suppress("unused")
    fun onUnauthorizedTokenExpired() {
        clearSession()
        _sessionExpiredEvent.value = true
    }

    fun resetSessionExpiredEvent() {
        _sessionExpiredEvent.value = false
    }

    private fun loadUserFromPrefs(): User? {
        val id = prefs.getLong("user_id", -1L)
        if (id == -1L) return null

        val username = prefs.getString("username", "") ?: ""
        val email = prefs.getString("email", "") ?: ""
        val fullName = prefs.getString("full_name", "") ?: ""
        val roleStr = prefs.getString("role", UserRole.STAFF.name) ?: UserRole.STAFF.name
        val role = try { UserRole.valueOf(roleStr) } catch (_: Exception) { UserRole.STAFF }
        val isActive = prefs.getBoolean("is_active", true)
        val token = prefs.getString("auth_token", null)
        val tokenExpiry = prefs.getLong("token_expiry", 0L)

        // If token expiry is set and passed, session is invalid
        if ((tokenExpiry > 0) && (System.currentTimeMillis() > tokenExpiry)) {
            prefs.edit { clear() }
            return null
        }

        return User(
            id = id,
            username = username,
            email = email.ifBlank { null },
            fullName = fullName,
            role = role,
            isActive = isActive,
            token = token,
            tokenExpiryTimestamp = tokenExpiry,
        )
    }

    fun isLoggedIn(): Boolean = currentUser.value != null

    @Suppress("unused")
    fun isAdmin(): Boolean = currentUser.value?.role == UserRole.ADMIN
}
