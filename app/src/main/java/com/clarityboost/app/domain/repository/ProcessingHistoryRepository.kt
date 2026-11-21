package com.clarityboost.app.domain.repository

import com.clarityboost.app.data.model.ProcessingHistory
import kotlinx.coroutines.flow.Flow

interface ProcessingHistoryRepository {
    suspend fun createJob(job: ProcessingHistory): Result<String>
    fun observeJob(jobId: String): Flow<ProcessingHistory?>
    fun getJobHistory(userId: String, limit: Long = 50): Flow<List<ProcessingHistory>>
    fun getFavoritedJobs(userId: String): Flow<List<ProcessingHistory>>
    suspend fun toggleFavorite(jobId: String, isFavorited: Boolean): Result<Unit>
    suspend fun softDeleteJob(jobId: String): Result<Unit>
    suspend fun updateJob(jobId: String, updates: Map<String, Any>): Result<Unit>
    suspend fun updateJobStatus(jobId: String, status: String, localEnhancedPath: String? = null, errorMessage: String? = null): Result<Unit>
    suspend fun markJobCompleted(
        jobId: String,
        localEnhancedPath: String,
        resultWidth: Int? = null,
        resultHeight: Int? = null,
        resultFileSizeBytes: Long? = null,
        processingTimeMs: Long? = null,
        completedAt: Long = System.currentTimeMillis()
    ): Result<Unit>
    suspend fun getActiveJobIds(): Result<List<String>>
    fun getJobsByStatus(userId: String, status: String): Flow<List<ProcessingHistory>>
    fun getStorageUsed(userId: String): Flow<Long>
}
