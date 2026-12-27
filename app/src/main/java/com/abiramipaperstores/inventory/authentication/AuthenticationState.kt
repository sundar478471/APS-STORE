package com.abiramipaperstores.inventory.authentication

enum class AuthenticationState {
    UNAUTHENTICATED,
    PASSWORD_AUTHENTICATED,
    BIOMETRIC_ENROLLED,
    BIOMETRIC_AUTHENTICATING,
    AUTHENTICATED,
    LOGGED_OUT
}
