package com.abiramipaperstores.inventory.data.auth

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseAuthRepository(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance(),
) {

    @Suppress("unused")
    fun isUserSignedIn(): Boolean {
        return firebaseAuth.currentUser != null
    }

    fun getCurrentUser(): FirebaseUser? {
        return firebaseAuth.currentUser
    }

    fun getCurrentUserUid(): String {
        return firebaseAuth.currentUser?.uid.orEmpty()
    }

    fun validateGmailEmail(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            return "Email address is required."
        }
        if (trimmed.any { it.isUpperCase() } || !trimmed.endsWith("@gmail.com")) {
            return "Please enter a valid lowercase @gmail.com address."
        }
        val parts = trimmed.split("@")
        if ((parts.size != 2) || parts[0].isEmpty()) {
            return "Please enter a valid lowercase @gmail.com address."
        }
        return null // Valid
    }

    suspend fun signInWithEmailAndPassword(email: String, password: String): Result<String> {
        validateGmailEmail(email)?.let { return Result.failure(IllegalArgumentException("Invalid user ID / password")) }

        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid user ID / password"))
        }

        return try {
            val authResult = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(Exception("Invalid user ID / password"))

            val tokenResult = firebaseUser.getIdToken(true).await()
            val idToken = tokenResult.token
                ?: return Result.failure(Exception("Invalid user ID / password"))

            Result.success(idToken)
        } catch (ex: Exception) {
            val friendlyMsg = mapFirebaseExceptionToFriendlyMessage(ex)
            Result.failure(Exception(friendlyMsg))
        }
    }

    suspend fun registerWithEmailAndPassword(email: String, password: String): Result<String> {
        val validationError = validateGmailEmail(email)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }

        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }

        return try {
            val authResult = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = authResult.user
                ?: return Result.failure(Exception("Firebase registration failed: User is null."))

            val tokenResult = firebaseUser.getIdToken(true).await()
            val idToken = tokenResult.token
                ?: return Result.failure(Exception("Failed to retrieve Firebase ID Token."))

            Result.success(idToken)
        } catch (ex: Exception) {
            val friendlyMsg = mapFirebaseExceptionToFriendlyMessage(ex)
            Result.failure(Exception(friendlyMsg))
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        val validationError = validateGmailEmail(email)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }

        return try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (ex: Exception) {
            val friendlyMsg = mapFirebaseExceptionToFriendlyMessage(ex)
            Result.failure(Exception(friendlyMsg))
        }
    }

    suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): Result<String> {
        val user = firebaseAuth.currentUser
            ?: return Result.failure(Exception("No Firebase user currently signed in."))

        return try {
            val tokenResult = user.getIdToken(forceRefresh).await()
            val token = tokenResult.token
                ?: return Result.failure(Exception("Failed to obtain Firebase ID Token."))
            Result.success(token)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    fun signOut() {
        firebaseAuth.signOut()
    }

    private fun mapFirebaseExceptionToFriendlyMessage(ex: Exception): String {
        val msg = ex.message ?: ""
        return when {
            msg.contains("EMAIL_EXISTS") || msg.contains("email-already-in-use") ->
                "An account already exists with this email address."
            msg.contains("NETWORK_ERROR") || msg.contains("network-request-failed") ->
                "Network connection error. Please check your internet connection."
            else -> "Invalid user ID / password"
        }
    }

    private suspend fun <T> Task<T>.await(): T {
        return suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                cont.resume(result)
            }
            addOnFailureListener { exception ->
                cont.resumeWithException(exception)
            }
        }
    }
}
