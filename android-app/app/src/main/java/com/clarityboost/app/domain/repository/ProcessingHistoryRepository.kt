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
    fun getJobsByStatus(userId: String, status: String): Flow<List<ProcessingHistory>>
    fun getStorageUsed(userId: String): Flow<Long>
}
