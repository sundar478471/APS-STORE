package com.abiramipaperstores.inventory.authentication

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.data.auth.FirebaseAuthRepository
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authRepository: AuthRepository,
    val sessionManager: SessionManager,
    private val firebaseAuthRepo: FirebaseAuthRepository = FirebaseAuthRepository()
) : ViewModel() {

    private val _selectedRole = MutableStateFlow(UserRole.ADMIN)
    val selectedRole: StateFlow<UserRole> = _selectedRole.asStateFlow()

    private val _usernameOrEmail = MutableStateFlow(
        if (sessionManager.isBiometricEnabled()) "" else sessionManager.getRememberedEmail()
    )
    val usernameOrEmail: StateFlow<String> = _usernameOrEmail.asStateFlow()

    private val _password = MutableStateFlow(
        if (sessionManager.isBiometricEnabled()) "" else sessionManager.getRememberedPassword()
    )
    val password: StateFlow<String> = _password.asStateFlow()

    private val _isRememberMeChecked = MutableStateFlow(
        if (sessionManager.isBiometricEnabled()) false else sessionManager.isRememberMeEnabled()
    )
    val isRememberMeChecked: StateFlow<Boolean> = _isRememberMeChecked.asStateFlow()

    private val _canShowBiometricButton = MutableStateFlow(false)
    val canShowBiometricButton: StateFlow<Boolean> = _canShowBiometricButton.asStateFlow()

    val authenticationState: StateFlow<AuthenticationState> = sessionManager.authenticationState

    private val _isPasswordVisible = MutableStateFlow(false)
    val isPasswordVisible: StateFlow<Boolean> = _isPasswordVisible.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _loginSuccessUser = MutableStateFlow<User?>(null)
    val loginSuccessUser: StateFlow<User?> = _loginSuccessUser.asStateFlow()

    fun checkBiometricAvailability(context: Context) {
        val status = BiometricPromptManager.getBiometricStatus(context)
        val isSupported = status == BiometricStatus.READY
        val isBioEnabled = sessionManager.isBiometricEnabled()
        val hasBoundCreds = sessionManager.getBiometricBoundEmail().isNotBlank()
        _canShowBiometricButton.value = isSupported && isBioEnabled && hasBoundCreds

        if (isBioEnabled) {
            // Ensure remembered credentials are not shown when biometric is active
            _usernameOrEmail.value = ""
            _password.value = ""
            _isRememberMeChecked.value = false
        }
    }

    fun onRoleSelect(role: UserRole) {
        _selectedRole.value = role
        _errorMessage.value = null
    }

    fun onUsernameOrEmailChange(newVal: String) {
        _usernameOrEmail.value = newVal
        _errorMessage.value = null
    }

    fun onPasswordChange(newVal: String) {
        _password.value = newVal
        _errorMessage.value = null
    }

    fun onRememberMeChange(checked: Boolean) {
        if (sessionManager.isBiometricEnabled() && checked) {
            _errorMessage.value = "Remember me is disabled while biometric login is active."
            return
        }
        _isRememberMeChecked.value = checked
        if (!checked) {
            sessionManager.clearRememberedCredentials()
        }
    }

    fun togglePasswordVisibility() {
        _isPasswordVisible.value = !_isPasswordVisible.value
    }

    fun login() {
        val input = _usernameOrEmail.value.trim().lowercase()
        val pass = _password.value

        if (input.isBlank()) {
            _errorMessage.value = "Email address is required."
            return
        }

        val emailValidationError = firebaseAuthRepo.validateGmailEmail(input)
        if (emailValidationError != null) {
            _errorMessage.value = emailValidationError
            return
        }

        if (pass.isBlank()) {
            _errorMessage.value = "Password is required."
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            val result = authRepository.login(input, pass, _selectedRole.value)
            _isLoading.value = false

            result.onSuccess { user ->
                if (_isRememberMeChecked.value && !sessionManager.isBiometricEnabled()) {
                    sessionManager.saveRememberedCredentials(input, pass)
                } else {
                    sessionManager.clearRememberedCredentials()
                }

                _loginSuccessUser.value = user
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Authentication failed."
            }
        }
    }

    fun loginWithBiometric(activity: FragmentActivity) {
        val savedEmail = sessionManager.getBiometricBoundEmail()
        val encryptedPass = sessionManager.getBiometricBoundPassword()
        val ivBase64 = sessionManager.getBiometricIv()
        val savedRole = sessionManager.getBiometricBoundRole()
        val uid = sessionManager.getBiometricBoundUid()

        if (encryptedPass.isBlank() || ivBase64.isBlank() || uid.isBlank()) {
            _errorMessage.value = "Biometric login is not configured for this account. Please sign in with your password."
            return
        }

        try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val decryptCipher = BiometricCipherHelper.getDecryptCipher(uid, iv)
            val cryptoObject = BiometricPrompt.CryptoObject(decryptCipher)

            _selectedRole.value = savedRole

            BiometricPromptManager.showBiometricPrompt(
                activity = activity,
                title = "APS STOCK Biometric Sign-In",
                subtitle = "Scan your fingerprint or face to sign in",
                cryptoObject = cryptoObject,
                onSuccess = { result ->
                    val cipher = result.cryptoObject?.cipher
                    if (cipher != null) {
                        try {
                            val encryptedBytes = Base64.decode(encryptedPass, Base64.NO_WRAP)
                            val decryptedBytes = cipher.doFinal(encryptedBytes)
                            val decryptedPass = String(decryptedBytes)

                            viewModelScope.launch {
                                _isLoading.value = true
                                _errorMessage.value = null

                                val loginResult = authRepository.login(savedEmail, decryptedPass, savedRole)
                                _isLoading.value = false

                                loginResult.onSuccess { user ->
                                    _loginSuccessUser.value = user
                                }.onFailure { ex ->
                                    _errorMessage.value = "Login failed: ${ex.localizedMessage ?: "Network or server error."}"
                                }
                            }
                        } catch (ex: Exception) {
                            _isLoading.value = false
                            _errorMessage.value = "Biometric decryption failed: ${ex.localizedMessage}. Please use password."
                        }
                    } else {
                        _errorMessage.value = "Biometric validation failed: Secure cipher not available."
                    }
                },
                onError = { userFacingMsg ->
                    _isLoading.value = false
                    if (userFacingMsg != null) {
                        _errorMessage.value = userFacingMsg
                    }
                }
            )
        } catch (ex: Exception) {
            _isLoading.value = false
            // Handle Keystore key invalidation / biometric configuration changes
            sessionManager.clearBiometricCredentials()
            _canShowBiometricButton.value = false
            _usernameOrEmail.value = sessionManager.getRememberedEmail()
            _password.value = sessionManager.getRememberedPassword()
            _errorMessage.value = "Biometric security settings changed on this device. Please sign in with password to re-enable."
        }
    }

    @Suppress("unused")
    fun enableBiometricInSession(activity: FragmentActivity, pass: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val currentUser = sessionManager.currentUser.value ?: run {
            onError("No active user session found.")
            return
        }

        try {
            val encryptCipher = BiometricCipherHelper.getEncryptCipher(currentUser.uid)
            val cryptoObject = BiometricPrompt.CryptoObject(encryptCipher)

            BiometricPromptManager.showBiometricPrompt(
                activity = activity,
                title = "Enable Biometric Login",
                subtitle = "Scan your fingerprint or face to enable biometric sign-in",
                cryptoObject = cryptoObject,
                onSuccess = { result ->
                    val cipher = result.cryptoObject?.cipher
                    if (cipher != null) {
                        try {
                            val encryptedBytes = cipher.doFinal(pass.toByteArray())
                            val encryptedPassBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
                            val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

                            sessionManager.saveBiometricCredentials(
                                email = currentUser.email ?: currentUser.username,
                                encryptedPass = encryptedPassBase64,
                                iv = ivBase64,
                                uid = currentUser.uid,
                                role = currentUser.role
                            )
                            _usernameOrEmail.value = ""
                            _password.value = ""
                            _isRememberMeChecked.value = false
                            onSuccess()
                        } catch (ex: Exception) {
                            onError("Biometric encryption failed: ${ex.localizedMessage}")
                        }
                    } else {
                        onError("Cipher initialization failed.")
                    }
                },
                onError = { userFacingMsg ->
                    onError(userFacingMsg ?: "Biometric setup was cancelled.")
                }
            )
        } catch (ex: Exception) {
            onError("Keystore error: ${ex.localizedMessage ?: "Could not initialize keys."}")
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _loginSuccessUser.value = null
            _usernameOrEmail.value = if (sessionManager.isBiometricEnabled()) "" else sessionManager.getRememberedEmail()
            _password.value = if (sessionManager.isBiometricEnabled()) "" else sessionManager.getRememberedPassword()
            _isRememberMeChecked.value = if (sessionManager.isBiometricEnabled()) false else sessionManager.isRememberMeEnabled()
        }
    }

    fun resetState() {
        _loginSuccessUser.value = null
        _errorMessage.value = null
    }
}
