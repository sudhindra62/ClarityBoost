package com.clarityboost.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.clarityboost.app.data.model.ProcessingHistory
import com.google.firebase.Timestamp

@Entity(
    tableName = "enhancement_jobs",
    indices = [
        Index(value = ["userId"]),
        Index(value = ["status"]),
        Index(value = ["createdAt"]),
        Index(value = ["userId", "isDeleted", "createdAt"])
    ]
)
data class EnhancementJobEntity(
    @PrimaryKey
    val jobId: String,
    val userId: String,
    val originalFileUrl: String = "",
    val enhancedFileUrl: String? = null,
    val fileType: String = "image", // image or video
    val enhancementType: String = "UPSCALE_4X",
    val status: String = "queued", // queued, processing, completed, failed, cancelled
    val progress: Int = 0,
    val errorMessage: String? = null,
    val fileSizeBytes: Long = 0L,
    val processingTimeMs: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val creditsUsed: Int = 0,
    val isFavorited: Boolean = false,
    val isDeleted: Boolean = false,
    val queuePosition: Int = 0,
    val estimatedTimeRemaining: String? = null,
    val resultFileSizeBytes: Long? = null,
    val originalWidth: Int? = null,
    val originalHeight: Int? = null,
    val resultWidth: Int? = null,
    val resultHeight: Int? = null,
    val isLocalJob: Boolean = true,
    val originalLocalUri: String? = null,
    val localEnhancedPath: String? = null,
    val isSyncedToRemote: Boolean = false
) {
    fun toProcessingHistory(): ProcessingHistory {
        return ProcessingHistory(
            jobId = jobId,
            userId = userId,
            originalFileUrl = originalFileUrl,
            enhancedFileUrl = enhancedFileUrl,
            fileType = fileType,
            enhancementType = enhancementType,
            status = status,
            progress = progress,
            errorMessage = errorMessage,
            fileSizeBytes = fileSizeBytes,
            processingTimeMs = processingTimeMs,
            createdAt = Timestamp(createdAt / 1000, ((createdAt % 1000) * 1_000_000).toInt()),
            completedAt = completedAt?.let { Timestamp(it / 1000, ((it % 1000) * 1_000_000).toInt()) },
            creditsUsed = creditsUsed,
            isFavorited = isFavorited,
            isDeleted = isDeleted,
            queuePosition = queuePosition,
            estimatedTimeRemaining = estimatedTimeRemaining,
            resultFileSizeBytes = resultFileSizeBytes,
            originalWidth = originalWidth,
            originalHeight = originalHeight,
            resultWidth = resultWidth,
            resultHeight = resultHeight,
            isLocalJob = isLocalJob,
            originalLocalUri = originalLocalUri,
            localEnhancedPath = localEnhancedPath
        )
    }

    companion object {
        fun fromProcessingHistory(job: ProcessingHistory, isSynced: Boolean = false): EnhancementJobEntity {
            val createdMillis = try {
                job.createdAt.seconds * 1000 + (job.createdAt.nanoseconds / 1_000_000)
            } catch (e: Exception) {
                System.currentTimeMillis()
            }
            val completedMillis = job.completedAt?.let {
                try {
                    it.seconds * 1000 + (it.nanoseconds / 1_000_000)
                } catch (e: Exception) {
                    null
                }
            }
            return EnhancementJobEntity(
                jobId = job.jobId,
                userId = job.userId,
                originalFileUrl = job.originalFileUrl,
                enhancedFileUrl = job.enhancedFileUrl,
                fileType = job.fileType.ifEmpty { "image" },
                enhancementType = job.enhancementType.ifEmpty { "UPSCALE_4X" },
                status = job.status.ifEmpty { "queued" },
                progress = job.progress,
                errorMessage = job.errorMessage,
                fileSizeBytes = job.fileSizeBytes,
                processingTimeMs = job.processingTimeMs,
                createdAt = createdMillis,
                completedAt = completedMillis,
                updatedAt = System.currentTimeMillis(),
                creditsUsed = job.creditsUsed,
                isFavorited = job.isFavorited,
                isDeleted = job.isDeleted,
                queuePosition = job.queuePosition,
                estimatedTimeRemaining = job.estimatedTimeRemaining,
                resultFileSizeBytes = job.resultFileSizeBytes,
                originalWidth = job.originalWidth,
                originalHeight = job.originalHeight,
                resultWidth = job.resultWidth,
                resultHeight = job.resultHeight,
                isLocalJob = job.isLocalJob,
                originalLocalUri = job.originalLocalUri,
                localEnhancedPath = job.localEnhancedPath,
                isSyncedToRemote = isSynced
            )
        }
    }
}
