package com.abiramipaperstores.inventory.sharedboard

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class SharedAuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {

    @Suppress("unused")
    val currentFirebaseUser: FirebaseUser?
        get() = auth.currentUser

    @Suppress("unused")
    val currentUid: String
        get() = auth.currentUser?.uid.orEmpty()

    suspend fun getAuthenticatedUser(): FirebaseUser {
        val existingUser = auth.currentUser
            ?: throw IllegalStateException("User is not authenticated. Please log in.")
        ensureUserProfileDoc(existingUser.uid)
        return existingUser
    }

    private suspend fun ensureUserProfileDoc(uid: String) {
        val userDocRef = firestore.collection("users").document(uid)
        val snapshot = userDocRef.get().await()
        if (!snapshot.exists()) {
            val defaultRole = UserRole.USER.name
            val shortUid = if (uid.length >= 6) uid.takeLast(6) else uid
            val profile = UserProfile(
                uid = uid,
                displayName = "User-$shortUid",
                role = defaultRole
            )
            userDocRef.set(profile, SetOptions.merge()).await()
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile> = callbackFlow {
        if (uid.isBlank()) {
            trySend(UserProfile())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("SharedAuthRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                if ((snapshot != null) && snapshot.exists()) {
                    val profile = snapshot.toObject(UserProfile::class.java) ?: UserProfile(uid = uid)
                    trySend(profile)
                } else {
                    trySend(UserProfile(uid = uid))
                }
            }

        awaitClose { listener.remove() }
    }

    @Suppress("unused")
    suspend fun updateUserRoleByAdmin(targetUid: String, newRole: UserRole): Result<Unit> {
        return try {
            firestore.collection("users").document(targetUid)
                .update("role", newRole.name)
                .await()
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }
}
