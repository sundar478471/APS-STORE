package com.abiramipaperstores.inventory.authentication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.data.auth.FirebaseAuthRepository
import com.abiramipaperstores.inventory.models.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RegisterViewModel(
    private val firebaseAuthRepo: FirebaseAuthRepository = FirebaseAuthRepository(),
) : ViewModel() {

    private val _fullName = MutableStateFlow("")
    val fullName: StateFlow<String> = _fullName.asStateFlow()

    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _selectedRole = MutableStateFlow(UserRole.STAFF)
    val selectedRole: StateFlow<UserRole> = _selectedRole.asStateFlow()

    private val _isLoading = MutableStateFlow(value = false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _registerSuccess = MutableStateFlow(value = false)
    val registerSuccess: StateFlow<Boolean> = _registerSuccess.asStateFlow()

    fun onFullNameChange(valStr: String) {
        _fullName.value = valStr
        _errorMessage.value = null
    }

    fun onEmailChange(valStr: String) {
        _email.value = valStr
        _errorMessage.value = null
    }

    fun onPasswordChange(valStr: String) {
        _password.value = valStr
        _errorMessage.value = null
    }

    fun onRoleSelect(role: UserRole) {
        _selectedRole.value = role
    }

    fun register() {
        val name = _fullName.value.trim()
        val em = _email.value.trim()
        val pass = _password.value

        if (name.isBlank()) {
            _errorMessage.value = "Full Name is required."
            return
        }

        val emailError = firebaseAuthRepo.validateGmailEmail(em)
        if (emailError != null) {
            _errorMessage.value = emailError
            return
        }

        if (pass.length < 6) {
            _errorMessage.value = "Password must be at least 6 characters."
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            val result = firebaseAuthRepo.registerWithEmailAndPassword(em, pass)
            _isLoading.value = false

            result.onSuccess {
                _registerSuccess.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Registration failed."
            }
        }
    }

    fun resetState() {
        _registerSuccess.value = false
        _errorMessage.value = null
    }
}
