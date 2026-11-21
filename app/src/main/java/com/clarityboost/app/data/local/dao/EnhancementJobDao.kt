package com.clarityboost.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.clarityboost.app.data.local.entity.EnhancementJobEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EnhancementJobDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: EnhancementJobEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJobs(jobs: List<EnhancementJobEntity>)

    @Update
    suspend fun updateJob(job: EnhancementJobEntity): Int

    @Query("SELECT * FROM enhancement_jobs WHERE jobId = :jobId LIMIT 1")
    suspend fun getJobById(jobId: String): EnhancementJobEntity?

    @Query("SELECT * FROM enhancement_jobs WHERE jobId = :jobId LIMIT 1")
    fun observeJobById(jobId: String): Flow<EnhancementJobEntity?>

    @Query("""
        SELECT * FROM enhancement_jobs 
        WHERE (
            (:userId IN ('guest', 'guest_user') AND userId IN ('guest', 'guest_user'))
            OR 
            (:userId NOT IN ('guest', 'guest_user') AND (userId = :userId OR userId IN ('guest', 'guest_user')))
        )
        AND isDeleted = 0 
        ORDER BY createdAt DESC 
        LIMIT :limit
    """)
    fun getJobHistory(userId: String, limit: Long = 50): Flow<List<EnhancementJobEntity>>

    @Query("""
        SELECT * FROM enhancement_jobs 
        WHERE (
            (:userId IN ('guest', 'guest_user') AND userId IN ('guest', 'guest_user'))
            OR 
            (:userId NOT IN ('guest', 'guest_user') AND (userId = :userId OR userId IN ('guest', 'guest_user')))
        )
        AND isFavorited = 1 
        AND isDeleted = 0 
        ORDER BY createdAt DESC 
        LIMIT :limit
    """)
    fun getFavoritedJobs(userId: String, limit: Long = 50): Flow<List<EnhancementJobEntity>>

    @Query("""
        SELECT * FROM enhancement_jobs 
        WHERE (
            (:userId IN ('guest', 'guest_user') AND userId IN ('guest', 'guest_user'))
            OR 
            (:userId NOT IN ('guest', 'guest_user') AND (userId = :userId OR userId IN ('guest', 'guest_user')))
        )
        AND status = :status 
        AND isDeleted = 0 
        ORDER BY createdAt DESC 
        LIMIT :limit
    """)
    fun getJobsByStatus(userId: String, status: String, limit: Long = 50): Flow<List<EnhancementJobEntity>>

    @Query("UPDATE enhancement_jobs SET isFavorited = :isFavorited, updatedAt = :updatedAt WHERE jobId = :jobId")
    suspend fun updateFavorite(jobId: String, isFavorited: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE enhancement_jobs SET isDeleted = 1, updatedAt = :updatedAt WHERE jobId = :jobId")
    suspend fun softDelete(jobId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("""
        UPDATE enhancement_jobs 
        SET status = :status, 
            localEnhancedPath = COALESCE(:localEnhancedPath, localEnhancedPath), 
            errorMessage = :errorMessage, 
            completedAt = COALESCE(:completedAt, completedAt), 
            progress = CASE WHEN :status = 'completed' THEN 100 ELSE progress END,
            updatedAt = :updatedAt 
        WHERE jobId = :jobId
    """)
    suspend fun updateJobStatus(
        jobId: String,
        status: String,
        localEnhancedPath: String?,
        errorMessage: String?,
        completedAt: Long?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("SELECT * FROM enhancement_jobs WHERE isSyncedToRemote = 0 AND isDeleted = 0")
    suspend fun getUnsyncedJobs(): List<EnhancementJobEntity>

    @Query("UPDATE enhancement_jobs SET isSyncedToRemote = 1 WHERE jobId = :jobId")
    suspend fun markSynced(jobId: String)

    @Query("""
        SELECT SUM(fileSizeBytes) FROM enhancement_jobs 
        WHERE (
            (:userId IN ('guest', 'guest_user') AND userId IN ('guest', 'guest_user'))
            OR 
            (:userId NOT IN ('guest', 'guest_user') AND (userId = :userId OR userId IN ('guest', 'guest_user')))
        )
        AND isDeleted = 0
    """)
    fun getStorageUsed(userId: String): Flow<Long?>

    @Query("""
        UPDATE enhancement_jobs 
        SET status = 'completed', 
            localEnhancedPath = :localEnhancedPath, 
            resultWidth = COALESCE(:resultWidth, resultWidth),
            resultHeight = COALESCE(:resultHeight, resultHeight),
            resultFileSizeBytes = COALESCE(:resultFileSizeBytes, resultFileSizeBytes),
            processingTimeMs = COALESCE(:processingTimeMs, processingTimeMs),
            completedAt = :completedAt, 
            progress = 100,
            updatedAt = :updatedAt 
        WHERE jobId = :jobId
    """)
    suspend fun markJobCompleted(
        jobId: String,
        localEnhancedPath: String,
        resultWidth: Int?,
        resultHeight: Int?,
        resultFileSizeBytes: Long?,
        processingTimeMs: Long?,
        completedAt: Long,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("SELECT jobId FROM enhancement_jobs WHERE status IN ('queued', 'processing') AND isDeleted = 0")
    suspend fun getActiveJobIds(): List<String>

    @Query("DELETE FROM enhancement_jobs WHERE jobId = :jobId")
    suspend fun deletePermanently(jobId: String)

    @Query("DELETE FROM enhancement_jobs")
    suspend fun clearAll()
}
