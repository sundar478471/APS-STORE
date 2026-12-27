package com.abiramipaperstores.inventory.repository

import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import kotlinx.coroutines.flow.StateFlow

interface AuthRepository {
    suspend fun login(usernameOrEmail: String, password: String, requestedRole: UserRole = UserRole.ADMIN): Result<User>
    suspend fun logout(): Result<Unit>
    suspend fun getCurrentUser(): Result<User>
    fun getSessionFlow(): StateFlow<User?>
    suspend fun restoreSession(): User?
}
