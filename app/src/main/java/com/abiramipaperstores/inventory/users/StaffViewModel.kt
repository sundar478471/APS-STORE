package com.abiramipaperstores.inventory.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import com.abiramipaperstores.inventory.repository.UserRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class StaffStatusFilter(val displayName: String) {
    ALL("All Staff"),
    ACTIVE("Active"),
    INACTIVE("Inactive")
}

class StaffViewModel(
    private val userRepository: UserRepository,
    val currentUser: User?,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow(StaffStatusFilter.ALL)
    val statusFilter: StateFlow<StaffStatusFilter> = _statusFilter.asStateFlow()

    val staffList: StateFlow<List<User>> = combine(
        userRepository.getAllUsersFlow(),
        _searchQuery,
        _statusFilter
    ) { users, query, filter ->
        users.filter { user ->
            val matchesQuery = query.isBlank() ||
                    (user.fullName.contains(query, ignoreCase = true)) ||
                    (user.username.contains(query, ignoreCase = true)) ||
                    ((user.email != null) && user.email.contains(query, ignoreCase = true)) ||
                    ((user.mobileNumber != null) && user.mobileNumber.contains(query, ignoreCase = true))

            val matchesStatus = when (filter) {
                StaffStatusFilter.ALL -> true
                StaffStatusFilter.ACTIVE -> user.isActive
                StaffStatusFilter.INACTIVE -> !user.isActive
            }

            matchesQuery && matchesStatus
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isSaving = MutableStateFlow(value = false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _userCreated = MutableStateFlow(false)
    val userCreated: StateFlow<Boolean> = _userCreated.asStateFlow()

    fun onSearchQueryChange(query: String) { _searchQuery.value = query }
    fun onStatusFilterSelect(filter: StaffStatusFilter) { _statusFilter.value = filter }

    fun createStaffUser(
        username: String,
        passwordHash: String,
        fullName: String,
        mobileNumber: String,
        email: String,
        assignedPermissions: List<Permission>
    ) {
        val admin = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null

            val result = userRepository.createStaffMember(
                username = username,
                passwordHash = passwordHash,
                fullName = fullName,
                mobileNumber = mobileNumber,
                email = email,
                assignedPermissions = assignedPermissions,
                adminUser = admin
            )

            _isSaving.value = false
            result.onSuccess {
                _userCreated.value = true
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to create staff account."
            }
        }
    }

    fun updateStaffDetails(
        userId: Long,
        fullName: String,
        mobileNumber: String,
        email: String,
        username: String,
        onSuccess: () -> Unit
    ) {
        val admin = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            _errorMessage.value = null

            val result = userRepository.updateStaffDetails(
                userId = userId,
                fullName = fullName,
                mobileNumber = mobileNumber,
                email = email,
                username = username,
                adminUser = admin
            )

            _isSaving.value = false
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to update staff details."
            }
        }
    }

    fun updatePermissions(userId: Long, permissions: List<Permission>, onSuccess: () -> Unit) {
        val admin = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = userRepository.updateStaffPermissions(userId, permissions, admin)
            _isSaving.value = false
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to update permissions."
            }
        }
    }

    fun changeRole(userId: Long, newRole: UserRole, onSuccess: () -> Unit) {
        val admin = currentUser ?: return
        viewModelScope.launch {
            _isSaving.value = true
            val result = userRepository.changeUserRole(userId, newRole, admin)
            _isSaving.value = false
            result.onSuccess {
                onSuccess()
            }.onFailure { ex ->
                _errorMessage.value = ex.localizedMessage ?: "Failed to change user role."
            }
        }
    }

    fun toggleUserStatus(userId: Long, currentActiveState: Boolean) {
        val admin = currentUser ?: return
        viewModelScope.launch {
            try {
                userRepository.toggleUserStatus(userId, !currentActiveState, admin)
            } catch (ex: Exception) {
                _errorMessage.value = "Failed to update user status: ${ex.localizedMessage}"
            }
        }
    }

    fun resetState() {
        _userCreated.value = false
        _errorMessage.value = null
    }
}
