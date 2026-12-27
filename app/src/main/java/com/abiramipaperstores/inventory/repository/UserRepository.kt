package com.abiramipaperstores.inventory.repository

import android.content.Context
import android.util.Log
import android.util.Patterns
import com.abiramipaperstores.inventory.backup.CloudflareD1SyncHelper
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.abiramipaperstores.inventory.models.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    /**
     * Realtime User List from Cloud Firestore.
     * Updates automatically on all authorized devices when any user is created/updated/deleted.
     */
    fun getAllUsersFlow(): Flow<List<User>> = callbackFlow {
        val listenerRegistration = firestore.collection(FirestoreCollections.USERS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("UserRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                val usersList = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        val uid = doc.id
                        val username = doc.getString("username").orEmpty()
                        val email = doc.getString("email")
                        val fullName = doc.getString("fullName") ?: doc.getString("displayName").orEmpty()
                        val mobileNumber = doc.getString("mobileNumber")
                        val roleStr = doc.getString("role") ?: UserRole.STAFF.name
                        val role = try { UserRole.valueOf(roleStr.uppercase()) } catch (_: Exception) { UserRole.STAFF }
                        val isActive = doc.getBoolean("isActive") ?: true
                        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                        val lastLogin = doc.getLong("lastLogin")

                        val permissionsRaw = doc["assignedPermissions"]
                        val permissions = if (permissionsRaw is List<*>) {
                            permissionsRaw.mapNotNull { item ->
                                try { Permission.valueOf(item.toString()) } catch (_: Exception) { null }
                            }
                        } else {
                            User.defaultStaffPermissions
                        }

                        val numericId = (doc.getLong("id") ?: uid.hashCode().toLong()).coerceAtLeast(1L)

                        User(
                            id = numericId,
                            uid = uid,
                            username = username.ifBlank { email?.substringBefore("@") ?: "user" },
                            mobileNumber = mobileNumber,
                            email = email,
                            fullName = fullName,
                            role = role,
                            assignedPermissions = permissions,
                            isActive = isActive,
                            createdAt = createdAt,
                            lastLogin = lastLogin
                        )
                    } catch (_: Exception) {
                        null
                    }
                } ?: emptyList()

                trySend(usersList)
            }

        awaitClose {
            listenerRegistration.remove()
        }
    }

    /**
     * Create a Staff / User account cleanly:
     * 1. Uses a temporary secondary FirebaseApp & FirebaseAuth instance to create the account in Firebase Auth
     *    WITHOUT logging out or replacing the Admin's active FirebaseAuth session on this device.
     * 2. Writes the Firestore user document users/{uid} using the primary authorized Admin session.
     * 3. Deletes the temporary secondary FirebaseApp instance.
     */
    suspend fun createStaffMember(
        username: String,
        passwordHash: String,
        fullName: String,
        mobileNumber: String,
        email: String,
        assignedPermissions: List<Permission>,
        adminUser: User
    ): Result<Long> {
        val cleanUsername = username.trim().lowercase()
        val cleanEmail = email.trim().lowercase()
        val cleanMobile = mobileNumber.trim()

        if (cleanUsername.isBlank() || passwordHash.isBlank() || fullName.isBlank()) {
            return Result.failure(Exception("Username, password, and full name are required."))
        }

        if (cleanMobile.length < 10) {
            return Result.failure(Exception("Please enter a valid 10-digit mobile number."))
        }

        if (cleanEmail.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches() || !cleanEmail.endsWith("@gmail.com")) {
            return Result.failure(Exception("Please enter a valid lowercase @gmail.com email address."))
        }

        val primaryApp = FirebaseApp.getInstance()
        val secondaryAppName = "SecondaryAuthApp_${System.currentTimeMillis()}"
        var secondaryApp: FirebaseApp? = null

        return try {
            secondaryApp = FirebaseApp.initializeApp(context, primaryApp.options, secondaryAppName)
            val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)

            val authResult = secondaryAuth.createUserWithEmailAndPassword(cleanEmail, passwordHash).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(Exception("Failed to create Firebase Authentication account."))

            val newUid = firebaseUser.uid
            val numericId = generateUniqueNumericId(newUid)

            val userDoc = mapOf(
                "id" to numericId,
                "uid" to newUid,
                "username" to cleanUsername,
                "email" to cleanEmail,
                "fullName" to fullName.trim(),
                "role" to UserRole.STAFF.name,
                "mobileNumber" to cleanMobile,
                "assignedPermissions" to assignedPermissions.map { it.name },
                "isActive" to true,
                "createdAt" to System.currentTimeMillis(),
                "lastLogin" to null
            )

            // Write Firestore document using Admin's primary authorized session
            firestore.collection(FirestoreCollections.USERS)
                .document(newUid)
                .set(userDoc)
                .await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(numericId)
        } catch (ex: Exception) {
            val friendlyMsg = mapFirebaseError(ex)
            Result.failure(Exception(friendlyMsg))
        } finally {
            try {
                secondaryApp?.let { app ->
                    FirebaseAuth.getInstance(app).signOut()
                    app.delete()
                }
            } catch (_: Exception) {}
        }
    }

    suspend fun changeUserRole(
        userId: Long,
        newRole: UserRole,
        adminUser: User
    ): Result<Unit> {
        if (adminUser.role != UserRole.ADMIN) {
            return Result.failure(Exception("Only Administrators can modify user roles."))
        }

        val allUsers = getAllUsersFlow().firstOrNull() ?: emptyList()
        val targetUser = allUsers.find { (it.id == userId) || (it.uid == userId.toString()) }
            ?: return Result.failure(Exception("Target user not found."))

        if (targetUser.role == newRole) {
            return Result.success(Unit)
        }

        // Prevent demoting the last active Admin account
        if (targetUser.role == UserRole.ADMIN) {
            val adminCount = allUsers.count { it.role == UserRole.ADMIN && it.isActive }
            if (adminCount <= 1) {
                return Result.failure(Exception("Cannot demote the last Administrator account."))
            }
        }

        return try {
            firestore.collection(FirestoreCollections.USERS)
                .document(targetUser.uid)
                .update("role", newRole.name)
                .await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update role: ${ex.localizedMessage}"))
        }
    }

    suspend fun updateStaffPermissions(
        userId: Long,
        newPermissions: List<Permission>,
        adminUser: User
    ): Result<Unit> {
        if (adminUser.role != UserRole.ADMIN) {
            return Result.failure(Exception("Only Administrators can modify staff permissions."))
        }

        val allUsers = getAllUsersFlow().firstOrNull() ?: emptyList()
        val targetUser = allUsers.find { (it.id == userId) || (it.uid == userId.toString()) }
            ?: return Result.failure(Exception("Target staff user not found."))

        return try {
            firestore.collection(FirestoreCollections.USERS)
                .document(targetUser.uid)
                .update("assignedPermissions", newPermissions.map { it.name })
                .await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update permissions: ${ex.localizedMessage}"))
        }
    }

    suspend fun updateStaffDetails(
        userId: Long,
        fullName: String,
        mobileNumber: String,
        email: String,
        username: String,
        adminUser: User
    ): Result<Unit> {
        if (adminUser.role != UserRole.ADMIN) {
            return Result.failure(Exception("Only Administrators can edit staff details."))
        }

        val allUsers = getAllUsersFlow().firstOrNull() ?: emptyList()
        val targetUser = allUsers.find { (it.id == userId) || (it.uid == userId.toString()) }
            ?: return Result.failure(Exception("Target staff user not found."))

        val cleanEmail = email.trim().lowercase()
        val cleanMobile = mobileNumber.trim()
        val cleanName = fullName.trim()
        val cleanUsername = username.trim().lowercase()

        if (cleanName.isBlank() || cleanUsername.isBlank()) {
            return Result.failure(Exception("Full name and username are required."))
        }

        if (cleanMobile.length < 10) {
            return Result.failure(Exception("Please enter a valid 10-digit mobile number."))
        }

        if (cleanEmail.isNotBlank() && (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches() || !cleanEmail.endsWith("@gmail.com"))) {
            return Result.failure(Exception("Please enter a valid lowercase @gmail.com email address."))
        }

        val updates = mapOf(
            "fullName" to cleanName,
            "mobileNumber" to cleanMobile,
            "email" to cleanEmail,
            "username" to cleanUsername
        )

        return try {
            firestore.collection(FirestoreCollections.USERS)
                .document(targetUser.uid)
                .update(updates)
                .await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update staff details: ${ex.localizedMessage}"))
        }
    }

    suspend fun toggleUserStatus(userId: Long, newActiveState: Boolean, adminUser: User): Result<Unit> {
        if (adminUser.role != UserRole.ADMIN) {
            return Result.failure(Exception("Only Administrators can modify staff status."))
        }

        val allUsers = getAllUsersFlow().firstOrNull() ?: emptyList()
        val targetUser = allUsers.find { (it.id == userId) || (it.uid == userId.toString()) }
            ?: return Result.failure(Exception("Target staff user not found."))

        return try {
            firestore.collection(FirestoreCollections.USERS)
                .document(targetUser.uid)
                .update("isActive", newActiveState)
                .await()

            try { CloudflareD1SyncHelper.triggerAutoSyncToD1(firestore) } catch (_: Exception) {}

            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(Exception("Failed to update status: ${ex.localizedMessage}"))
        }
    }

    private fun mapFirebaseError(ex: Exception): String {
        val msg = ex.message ?: ""
        return when {
            msg.contains("EMAIL_EXISTS") || msg.contains("email-already-in-use") ->
                "An account already exists with this email address."
            else -> ex.localizedMessage ?: "Failed to create staff account."
        }
    }
}
