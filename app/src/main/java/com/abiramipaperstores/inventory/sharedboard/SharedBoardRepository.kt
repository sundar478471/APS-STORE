package com.abiramipaperstores.inventory.sharedboard

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class SharedBoardRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val authRepo: SharedAuthRepository = SharedAuthRepository(),
) {

    private val collectionRef = firestore.collection("shared_items")

    suspend fun createItem(title: String, desc: String): Result<String> {
        val cleanTitle = title.trim()
        val cleanDesc = desc.trim()

        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Title cannot be empty."))
        }

        return try {
            val user = authRepo.getAuthenticatedUser()
            val docRef = collectionRef.document()
            val shortUid = if (user.uid.length >= 6) user.uid.takeLast(6) else user.uid

            val itemData = hashMapOf(
                "id" to docRef.id,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "creatorId" to user.uid,
                "creatorName" to "User-$shortUid",
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.set(itemData).await()
            Result.success(docRef.id)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    fun observeItems(): Flow<List<SharedItem>> = callbackFlow {
        val listener = collectionRef
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("SharedBoardRepository", "Snapshot error [code=${error.code}]: ${error.message}", error)
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(SharedItem::class.java)?.copy(id = doc.id)
                    }
                    trySend(items)
                } else {
                    trySend(emptyList())
                }
            }

        awaitClose { listener.remove() }
    }

    suspend fun updateItem(id: String, newTitle: String, newDesc: String): Result<Unit> {
        val cleanTitle = newTitle.trim()
        val cleanDesc = newDesc.trim()

        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Title cannot be empty."))
        }

        return try {
            val updates = hashMapOf(
            "title" to cleanTitle,
            "description" to cleanDesc,
            "updatedAt" to FieldValue.serverTimestamp()
        )
            collectionRef.document(id).update(updates).await()
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }

    suspend fun deleteItem(id: String): Result<Unit> {
        return try {
            collectionRef.document(id).delete().await()
            Result.success(Unit)
        } catch (ex: Exception) {
            Result.failure(ex)
        }
    }
}
