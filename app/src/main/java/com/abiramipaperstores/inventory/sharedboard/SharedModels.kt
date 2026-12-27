package com.abiramipaperstores.inventory.sharedboard

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

enum class UserRole {
    ADMIN,
    USER
}

data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val role: String = UserRole.USER.name,
) {
    val isAdmin: Boolean get() = role.equals(UserRole.ADMIN.name, ignoreCase = true)
}

data class SharedItem(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    @ServerTimestamp val updatedAt: Date? = null
)
