package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.BloodRequest
import com.example.data.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BloodAlertRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = FirebaseAuth.getInstance()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("রক্তদাতা বা গ্রহীতাকে অবশ্যই Google অ্যাকাউন্টে সাইন ইন থাকতে হবে।")
    }

    /**
     * Observes current user profile in real-time.
     */
    fun observeUserProfile(userId: String): Flow<UserProfile?> = callbackFlow {
        val docRef = db.collection("users").document(userId)
        val registration = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.GET, docRef.path)
                close(error)
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val profile = snapshot.toObject(UserProfile::class.java)
                trySend(profile)
            } else {
                trySend(null)
            }
        }
        awaitClose { registration.remove() }
    }.catch { error ->
        if (error is Exception) {
            handleFirestoreError(error, OperationType.GET, "users/$userId")
        }
        emit(null)
    }

    /**
     * Saves or updates user profile.
     */
    suspend fun saveUserProfile(profile: UserProfile): Result<Unit> {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
        return try {
            val existingSnapshot = docRef.get().await()
            val payload = profile.toMap().toMutableMap()
            payload["userId"] = uid
            if (!existingSnapshot.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            } else {
                val existingCreatedAt = existingSnapshot.get("createdAt")
                if (existingCreatedAt != null) {
                    payload["createdAt"] = existingCreatedAt
                }
            }
            payload["updatedAt"] = FieldValue.serverTimestamp()

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Observes all active emergency blood requests.
     */
    fun observeActiveRequests(): Flow<List<BloodRequest>> {
        val path = "requests"
        return db.collection(path)
            .whereEqualTo("status", "ACTIVE")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BloodRequest::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is Exception) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    /**
     * Observes blood requests created by the current user.
     */
    fun observeUserRequests(userId: String): Flow<List<BloodRequest>> {
        val path = "requests"
        return db.collection(path)
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BloodRequest::class.java)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                if (error is Exception) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                emit(emptyList())
            }
    }

    /**
     * Submits a new emergency blood request.
     */
    suspend fun createBloodRequest(request: BloodRequest): Result<String> {
        val uid = requireUserId()
        val collectionRef = db.collection("requests")
        val docRef = collectionRef.document()
        val generatedId = docRef.id

        return try {
            val payload = request.toMap().toMutableMap()
            payload["requestId"] = generatedId
            payload["userId"] = uid
            payload["status"] = "ACTIVE"
            payload["createdAt"] = FieldValue.serverTimestamp()
            payload["updatedAt"] = FieldValue.serverTimestamp()

            docRef.set(payload).await()
            Result.success(generatedId)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    /**
     * Updates request status (e.g. FULFILLED or CANCELLED).
     */
    suspend fun updateRequestStatus(requestId: String, newStatus: String): Result<Unit> {
        requireUserId()
        val docRef = db.collection("requests").document(requestId)
        return try {
            val updates = mapOf(
                "status" to newStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }
}
