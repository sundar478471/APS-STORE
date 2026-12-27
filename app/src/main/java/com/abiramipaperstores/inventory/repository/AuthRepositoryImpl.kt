package com.abiramipaperstores.inventory.repository

import com.abiramipaperstores.inventory.authentication.SessionManager
import com.abiramipaperstores.inventory.data.auth.FirebaseAuthRepository
import com.abiramipaperstores.inventory.data.firestore.FirestoreCollections
import com.abiramipaperstores.inventory.models.*
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

class AuthRepositoryImpl(
    private val sessionManager: SessionManager,
    private val firebaseAuthRepo: FirebaseAuthRepository = FirebaseAuthRepository(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : AuthRepository {

    override suspend fun login(usernameOrEmail: String, password: String, requestedRole: UserRole): Result<User> {
        val cleanInput = usernameOrEmail.trim().lowercase()
        if (cleanInput.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid user ID / password"))
        }

        // Validate @gmail.com domain & lowercase requirement
        val emailValidationError = firebaseAuthRepo.validateGmailEmail(cleanInput)
        if (emailValidationError != null) {
            return Result.failure(IllegalArgumentException("Invalid user ID / password"))
        }

        // Step 1: Firebase Authentication Sign-In
        val firebaseAuthResult = firebaseAuthRepo.signInWithEmailAndPassword(cleanInput, password)
        val firebaseToken = firebaseAuthResult.getOrElse { ex ->
            val msg = ex.localizedMessage ?: ""
            val finalMsg = if (msg.contains("Network connection error", ignoreCase = true)) msg else "Invalid user ID / password"
            return Result.failure(Exception(finalMsg))
        }

        val firebaseUid = firebaseAuthRepo.getCurrentUserUid()
        if (firebaseUid.isBlank()) {
            return Result.failure(Exception("Invalid user ID / password"))
        }

        val isInitialAdmin = cleanInput == "sundar478471@gmail.com"

        // Step 2: Fetch User Document from Cloud Firestore
        return try {
            val userDocRef = firestore.collection(FirestoreCollections.USERS).document(firebaseUid)
            val docSnapshot = userDocRef.get().await()

            val actualRole: UserRole
            val displayName: String
            val mobileNumber: String?
            val permissions: List<Permission>
            val isActive: Boolean

            if (docSnapshot.exists()) {
                val roleStr = docSnapshot.getString("role") ?: UserRole.STAFF.name
                actualRole = if (isInitialAdmin) UserRole.ADMIN else try { UserRole.valueOf(roleStr.uppercase()) } catch (_: Exception) { UserRole.STAFF }
                displayName = docSnapshot.getString("fullName") ?: docSnapshot.getString("displayName") ?: cleanInput.substringBefore("@").capitalizeWords()
                mobileNumber = docSnapshot.getString("mobileNumber")
                isActive = docSnapshot.getBoolean("isActive") ?: true

                val rawPerms = docSnapshot.get("assignedPermissions")
                permissions = if (rawPerms is List<*>) {
                    rawPerms.mapNotNull { item ->
                        try { Permission.valueOf(item.toString()) } catch (_: Exception) { null }
                    }
                } else {
                    User.defaultStaffPermissions
                }
            } else {
                // Initialize user document in Firestore if signing in for first time
                actualRole = if (isInitialAdmin) UserRole.ADMIN else requestedRole
                displayName = if (isInitialAdmin) "Sundaram Alagappan" else cleanInput.substringBefore("@").capitalizeWords()
                mobileNumber = null
                permissions = User.defaultStaffPermissions
                isActive = true

                val initialDoc = mapOf(
                    "id" to generateUniqueNumericId(firebaseUid),
                    "uid" to firebaseUid,
                    "username" to cleanInput.substringBefore("@"),
                    "email" to cleanInput,
                    "fullName" to displayName,
                    "role" to actualRole.name,
                    "mobileNumber" to mobileNumber,
                    "assignedPermissions" to permissions.map { it.name },
                    "isActive" to isActive,
                    "createdAt" to System.currentTimeMillis(),
                    "lastLogin" to System.currentTimeMillis()
                )

                userDocRef.set(initialDoc).await()
            }

            // Update lastLogin timestamp in Firestore
            userDocRef.update("lastLogin", System.currentTimeMillis())

            // SERVER-SIDE ROLE ENFORCEMENT
            if (actualRole != requestedRole) {
                firebaseAuthRepo.signOut()
                return Result.failure(Exception("Invalid user ID / password"))
            }

            if (!isActive) {
                firebaseAuthRepo.signOut()
                return Result.failure(Exception("Invalid user ID / password"))
            }

            val numericId = generateUniqueNumericId(firebaseUid)
            val expiry = System.currentTimeMillis() + (3600 * 1000)

            val user = User(
                id = numericId,
                uid = firebaseUid,
                username = cleanInput.substringBefore("@"),
                email = cleanInput,
                fullName = displayName,
                mobileNumber = mobileNumber,
                role = actualRole,
                assignedPermissions = permissions,
                isActive = isActive,
                token = firebaseToken,
                tokenExpiryTimestamp = expiry
            )

            // Save user session locally
            sessionManager.saveUserSession(user, firebaseToken, expiry)

            Result.success(user)
        } catch (_: Exception) {
            firebaseAuthRepo.signOut()
            Result.failure(Exception("Invalid user ID / password"))
        }
    }

    override suspend fun logout(): Result<Unit> {
        firebaseAuthRepo.signOut()
        sessionManager.clearSession()
        return Result.success(Unit)
    }

    override suspend fun getCurrentUser(): Result<User> {
        val current = sessionManager.currentUser.value
            ?: return Result.failure(Exception("No active session found."))

        val tokenRes = firebaseAuthRepo.getFirebaseIdToken(forceRefresh = false)
        val activeToken = tokenRes.getOrNull() ?: current.token

        val updatedUser = current.copy(token = activeToken)
        sessionManager.saveUserSession(updatedUser)

        return Result.success(updatedUser)
    }

    override fun getSessionFlow(): StateFlow<User?> {
        return sessionManager.currentUser
    }

    override suspend fun restoreSession(): User? {
        val firebaseUser = firebaseAuthRepo.getCurrentUser()
        if ((firebaseUser != null) && (sessionManager.currentUser.value != null)) {
            return sessionManager.currentUser.value
        }
        return sessionManager.currentUser.value
    }

    private fun String.capitalizeWords(): String {
        return split(" ").joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }
}
