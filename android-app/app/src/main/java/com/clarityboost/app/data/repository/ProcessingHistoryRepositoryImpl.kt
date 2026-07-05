package com.clarityboost.app.data.repository

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.model.ProcessingQueue
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.utils.Constants
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ProcessingHistoryRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : ProcessingHistoryRepository {

    override suspend fun createJob(job: ProcessingHistory): Result<String> {
        return try {
            val historyCollection = firestore.collection("processing_history")
            val queueCollection = firestore.collection("processing_queue")
            
            // If jobId is empty, create a new document reference to generate an ID
            val docRef = if (job.jobId.isEmpty()) historyCollection.document() else historyCollection.document(job.jobId)
            val generatedJobId = docRef.id
            
            val jobWithId = job.copy(jobId = generatedJobId)
            
            val queueItem = ProcessingQueue(
                jobId = generatedJobId,
                userId = job.userId,
                fileUrl = job.originalFileUrl,
                fileType = job.fileType,
                enhancementType = job.enhancementType,
                priority = 2, // Defaulting to free priority, can be updated by cloud functions or if we fetch user tier
                retryCount = 0,
                createdAt = job.createdAt
            )
            
            firestore.runBatch { batch ->
                batch.set(docRef, jobWithId)
                batch.set(queueCollection.document(generatedJobId), queueItem)
            }.await()
            
            Result.success(generatedJobId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun observeJob(jobId: String): Flow<ProcessingHistory?> = callbackFlow {
        val listener = firestore.collection("processing_history")
            .document(jobId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val job = snapshot.toObject(ProcessingHistory::class.java)
                    trySend(job)
                } else {
                    trySend(null)
                }
            }
        awaitClose { listener.remove() }
    }

    override fun getJobHistory(userId: String, limit: Long): Flow<List<ProcessingHistory>> = kotlinx.coroutines.flow.flow {
        try {
            val snapshot = firestore.collection("processing_history")
                .whereEqualTo("userId", userId)
                .whereEqualTo("isDeleted", false)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20) // enforce limit locally as requested
                .get(com.google.firebase.firestore.Source.CACHE)
                .await()
            val jobs = snapshot.documents.mapNotNull { it.toObject(ProcessingHistory::class.java) }
            emit(jobs)
        } catch (e: Exception) {
            // fallback to server
            try {
                val snapshot = firestore.collection("processing_history")
                    .whereEqualTo("userId", userId)
                    .whereEqualTo("isDeleted", false)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(20)
                    .get(com.google.firebase.firestore.Source.SERVER)
                    .await()
                val jobs = snapshot.documents.mapNotNull { it.toObject(ProcessingHistory::class.java) }
                emit(jobs)
            } catch (e2: Exception) {
                emit(emptyList())
            }
        }
    }

    override fun getFavoritedJobs(userId: String): Flow<List<ProcessingHistory>> = kotlinx.coroutines.flow.flow {
        try {
            val snapshot = firestore.collection("processing_history")
                .whereEqualTo("userId", userId)
                .whereEqualTo("isFavorited", true)
                .whereEqualTo("isDeleted", false)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get(com.google.firebase.firestore.Source.CACHE)
                .await()
            val jobs = snapshot.documents.mapNotNull { it.toObject(ProcessingHistory::class.java) }
            emit(jobs)
        } catch (e: Exception) {
            emit(emptyList())
        }
    }

    override suspend fun toggleFavorite(jobId: String, isFavorited: Boolean): Result<Unit> {
        return try {
            firestore.collection("processing_history").document(jobId)
                .update("isFavorited", isFavorited).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun softDeleteJob(jobId: String): Result<Unit> {
        return try {
            firestore.collection("processing_history").document(jobId)
                .update("isDeleted", true).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateJob(jobId: String, updates: Map<String, Any>): Result<Unit> {
        return try {
            firestore.collection("processing_history").document(jobId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getJobsByStatus(userId: String, status: String): Flow<List<ProcessingHistory>> = callbackFlow {
        val listener = firestore.collection("processing_history")
            .whereEqualTo("userId", userId)
            .whereEqualTo("status", status)
            .whereEqualTo("isDeleted", false)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val jobs = snapshot.documents.mapNotNull { it.toObject(ProcessingHistory::class.java) }
                    trySend(jobs)
                } else {
                    trySend(emptyList())
                }
            }
        awaitClose { listener.remove() }
    }

    override fun getStorageUsed(userId: String): Flow<Long> = callbackFlow {
        val listener = firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val totalSize = snapshot.getLong("storageUsedBytes") ?: 0L
                    trySend(totalSize)
                } else {
                    trySend(0L)
                }
            }
        awaitClose { listener.remove() }
    }
}
