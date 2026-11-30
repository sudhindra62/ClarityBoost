package com.clarityboost.app.data.repository

import com.clarityboost.app.data.local.dao.EnhancementJobDao
import com.clarityboost.app.data.local.entity.EnhancementJobEntity
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.model.ProcessingQueue
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

class ProcessingHistoryRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val enhancementJobDao: EnhancementJobDao
) : ProcessingHistoryRepository {

    private val repositoryScope = CoroutineScope(Dispatchers.IO)

    override suspend fun createJob(job: ProcessingHistory): Result<String> {
        return try {
            // Stable Job ID generation
            val generatedJobId = if (job.jobId.isBlank()) UUID.randomUUID().toString() else job.jobId
            val jobWithId = job.copy(jobId = generatedJobId)

            // Step 1: Immediately persist to local Room database (Offline-First Source of Truth)
            val entity = EnhancementJobEntity.fromProcessingHistory(jobWithId, isSynced = false)
            enhancementJobDao.insertJob(entity)
            Timber.d("Local Room job created: %s", generatedJobId)

            // Step 2: Zero-Image-Egress minimal operational metadata sync for authenticated users only
            // Excludes originalFileUrl, localEnhancedPath, content:// URIs, and remote processing queues
            if (job.userId.isNotBlank() && job.userId != "guest" && job.userId != "guest_user") {
                repositoryScope.launch {
                    try {
                        withTimeout(2500L) {
                            val historyDoc = firestore.collection("processing_history").document(generatedJobId)
                            val rawMetadata = mutableMapOf<String, Any>(
                                "jobId" to generatedJobId,
                                "userId" to job.userId,
                                "enhancementType" to job.enhancementType,
                                "fileType" to job.fileType,
                                "status" to job.status,
                                "createdAt" to (job.createdAt ?: com.google.firebase.Timestamp.now()),
                                "creditsUsed" to job.creditsUsed,
                                "isFavorited" to job.isFavorited,
                                "isDeleted" to job.isDeleted,
                                "isLocalJob" to job.isLocalJob
                            )
                            job.creditBucket?.let { rawMetadata["creditBucket"] = it }
                            val sanitizedMetadata = FirestoreMetadataSanitizer.sanitizeJobMap(rawMetadata)
                            historyDoc.set(sanitizedMetadata, com.google.firebase.firestore.SetOptions.merge()).await()
                            enhancementJobDao.markSynced(generatedJobId)
                            Timber.d("Firestore minimal metadata sync completed for job: %s", generatedJobId)
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "Optional cloud sync skipped or timed out for job: %s", generatedJobId)
                    }
                }
            }

            Result.success(generatedJobId)
        } catch (e: Exception) {
            Timber.e(e, "Failed to create local job")
            Result.failure(e)
        }
    }

    override fun observeJob(jobId: String): Flow<ProcessingHistory?> {
        // Room Flow provides real-time reactive updates directly from SQLite
        return enhancementJobDao.observeJobById(jobId).map { it?.toProcessingHistory() }
    }

    override fun getJobHistory(userId: String, limit: Long): Flow<List<ProcessingHistory>> {
        // Room SQLite is the authoritative source of truth for history
        return enhancementJobDao.getJobHistory(userId, limit).map { entities ->
            entities.map { it.toProcessingHistory() }
        }
    }

    override fun getFavoritedJobs(userId: String): Flow<List<ProcessingHistory>> {
        return enhancementJobDao.getFavoritedJobs(userId).map { entities ->
            entities.map { it.toProcessingHistory() }
        }
    }

    override suspend fun toggleFavorite(jobId: String, isFavorited: Boolean): Result<Unit> {
        return try {
            enhancementJobDao.updateFavorite(jobId, isFavorited)
            repositoryScope.launch {
                try {
                    withTimeout(2000L) {
                        firestore.collection("processing_history").document(jobId)
                            .update("isFavorited", isFavorited).await()
                    }
                } catch (e: Exception) {
                    Timber.w("Optional Firestore toggleFavorite skipped: %s", e.message)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun softDeleteJob(jobId: String): Result<Unit> {
        return try {
            enhancementJobDao.softDelete(jobId)
            repositoryScope.launch {
                try {
                    withTimeout(2000L) {
                        firestore.collection("processing_history").document(jobId)
                            .update("isDeleted", true).await()
                    }
                } catch (e: Exception) {
                    Timber.w("Optional Firestore softDelete skipped: %s", e.message)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateJob(jobId: String, updates: Map<String, Any>): Result<Unit> {
        return try {
            val current = enhancementJobDao.getJobById(jobId)
            if (current != null) {
                val updated = current.copy(
                    status = updates["status"] as? String ?: current.status,
                    localEnhancedPath = updates["localEnhancedPath"] as? String ?: current.localEnhancedPath,
                    errorMessage = updates["errorMessage"] as? String ?: current.errorMessage,
                    progress = (updates["progress"] as? Number)?.toInt() ?: current.progress,
                    processingTimeMs = (updates["processingTimeMs"] as? Number)?.toLong() ?: current.processingTimeMs,
                    resultWidth = (updates["resultWidth"] as? Number)?.toInt() ?: current.resultWidth,
                    resultHeight = (updates["resultHeight"] as? Number)?.toInt() ?: current.resultHeight,
                    resultFileSizeBytes = (updates["resultFileSizeBytes"] as? Number)?.toLong() ?: current.resultFileSizeBytes,
                    originalWidth = (updates["originalWidth"] as? Number)?.toInt() ?: current.originalWidth,
                    originalHeight = (updates["originalHeight"] as? Number)?.toInt() ?: current.originalHeight,
                    completedAt = (updates["completedAt"] as? Number)?.toLong() ?: current.completedAt,
                    updatedAt = System.currentTimeMillis()
                )
                enhancementJobDao.updateJob(updated)
            }
            repositoryScope.launch {
                try {
                    withTimeout(2000L) {
                        // Zero-Image-Egress: Enforce strict explicit field allowlist (never blocklist)
                        val sanitizedUpdates = FirestoreMetadataSanitizer.sanitizeJobMap(updates)
                        if (sanitizedUpdates.isNotEmpty()) {
                            firestore.collection("processing_history").document(jobId)
                                .update(sanitizedUpdates).await()
                        }
                    }
                } catch (e: Exception) {
                    Timber.w("Optional Firestore updateJob skipped: %s", e.message)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun updateJobStatus(
        jobId: String,
        status: String,
        localEnhancedPath: String?,
        errorMessage: String?
    ): Result<Unit> {
        return try {
            val completedAt = if (status == "completed") System.currentTimeMillis() else null
            enhancementJobDao.updateJobStatus(
                jobId = jobId,
                status = status,
                localEnhancedPath = localEnhancedPath,
                errorMessage = errorMessage,
                completedAt = completedAt
            )
            repositoryScope.launch {
                try {
                    withTimeout(2000L) {
                        // Zero-Image-Egress: Enforce strict allowlist on status updates
                        val rawUpdates = mutableMapOf<String, Any>("status" to status)
                        if (errorMessage != null) rawUpdates["errorMessage"] = errorMessage
                        if (completedAt != null) rawUpdates["completedAt"] = com.google.firebase.Timestamp.now()
                        val updates = FirestoreMetadataSanitizer.sanitizeJobMap(rawUpdates)
                        if (updates.isNotEmpty()) {
                            firestore.collection("processing_history").document(jobId).update(updates).await()
                        }
                    }
                } catch (e: Exception) {
                    Timber.w("Optional Firestore updateJobStatus skipped: %s", e.message)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun markJobCompleted(
        jobId: String,
        localEnhancedPath: String,
        resultWidth: Int?,
        resultHeight: Int?,
        resultFileSizeBytes: Long?,
        processingTimeMs: Long?,
        completedAt: Long
    ): Result<Unit> {
        return try {
            val rowsUpdated = enhancementJobDao.markJobCompleted(
                jobId = jobId,
                localEnhancedPath = localEnhancedPath,
                resultWidth = resultWidth,
                resultHeight = resultHeight,
                resultFileSizeBytes = resultFileSizeBytes,
                processingTimeMs = processingTimeMs,
                completedAt = completedAt
            )
            if (rowsUpdated == 0) {
                enhancementJobDao.updateJobStatus(
                    jobId = jobId,
                    status = "completed",
                    localEnhancedPath = localEnhancedPath,
                    errorMessage = null,
                    completedAt = completedAt
                )
            }

            repositoryScope.launch {
                try {
                    withTimeout(2000L) {
                        // Zero-Image-Egress: Enforce strict allowlist; omit localEnhancedPath and image dimensions
                        val rawUpdates = mutableMapOf<String, Any>(
                            "status" to "completed",
                            "progress" to 100,
                            "completedAt" to com.google.firebase.Timestamp(java.util.Date(completedAt))
                        )
                        processingTimeMs?.let { rawUpdates["processingTimeMs"] = it }
                        val updates = FirestoreMetadataSanitizer.sanitizeJobMap(rawUpdates)

                        if (updates.isNotEmpty()) {
                            firestore.collection("processing_history").document(jobId).update(updates).await()
                        }
                    }
                } catch (e: Exception) {
                    Timber.w("Optional Firestore markJobCompleted skipped: %s", e.message)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Failed to mark job completed in DB for jobId=%s", jobId)
            Result.failure(e)
        }
    }

    override suspend fun getActiveJobIds(): Result<List<String>> {
        return try {
            val ids = enhancementJobDao.getActiveJobIds()
            Result.success(ids)
        } catch (e: Exception) {
            Timber.e(e, "Failed to get active job IDs from Room")
            Result.failure(e)
        }
    }

    override fun getJobsByStatus(userId: String, status: String): Flow<List<ProcessingHistory>> {
        return enhancementJobDao.getJobsByStatus(userId, status).map { entities ->
            entities.map { it.toProcessingHistory() }
        }
    }

    override fun getStorageUsed(userId: String): Flow<Long> {
        return enhancementJobDao.getStorageUsed(userId).map { it ?: 0L }
    }
}
