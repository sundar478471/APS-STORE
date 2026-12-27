package com.abiramipaperstores.inventory

import com.abiramipaperstores.inventory.authentication.AuthenticationState
import com.abiramipaperstores.inventory.models.Permission
import com.abiramipaperstores.inventory.models.User
import com.abiramipaperstores.inventory.models.UserRole
import org.junit.Assert.*
import org.junit.Test

class AuthenticationStateUnitTest {

    @Test
    fun authenticationStates_enumValues_areCorrect() {
        val states = AuthenticationState.entries
        assertTrue(states.contains(AuthenticationState.UNAUTHENTICATED))
        assertTrue(states.contains(AuthenticationState.PASSWORD_AUTHENTICATED))
        assertTrue(states.contains(AuthenticationState.BIOMETRIC_ENROLLED))
        assertTrue(states.contains(AuthenticationState.BIOMETRIC_AUTHENTICATING))
        assertTrue(states.contains(AuthenticationState.AUTHENTICATED))
        assertTrue(states.contains(AuthenticationState.LOGGED_OUT))
    }

    @Test
    fun userModel_defaultPermissions_areAssignedCorrectly() {
        val user = User(
            id = 1L,
            uid = "test_uid_123",
            username = "admin",
            email = "admin@gmail.com",
            fullName = "Admin User",
            role = UserRole.ADMIN,
            isActive = true
        )
        assertEquals("admin@gmail.com", user.email)
        assertEquals(UserRole.ADMIN, user.role)
        assertTrue(user.isActive)
        assertTrue(user.hasPermission(Permission.SYSTEM_SETTINGS))
    }
}
