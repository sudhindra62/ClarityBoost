package com.clarityboost.app.pipeline

import android.net.Uri
import com.clarityboost.app.ai.LocalImageEnhancer
import com.clarityboost.app.ai.LocalVideoEnhancer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.utils.CacheCleanupManager
import com.clarityboost.app.utils.MediaStoreSaver
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalProcessingPipeline @Inject constructor(
    private val localImageEnhancer: LocalImageEnhancer,
    private val localVideoEnhancer: LocalVideoEnhancer,
    private val mediaStoreSaver: MediaStoreSaver,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val notificationBuilder: NotificationBuilder,
    private val cacheCleanupManager: CacheCleanupManager
) {

    suspend fun processImage(inputUri: Uri, type: EnhancementType, jobId: String): Result<File> {
        processingHistoryRepository.updateJob(jobId, mapOf("status" to "processing"))
        val result = localImageEnhancer.enhance(inputUri, type, jobId)
        return handleResult(result, isVideo = false, type.title, jobId, inputUri)
    }

    suspend fun processVideo(inputUri: Uri, type: VideoEnhancementType, jobId: String): kotlinx.coroutines.flow.Flow<com.clarityboost.app.ai.VideoProgress> {
        processingHistoryRepository.updateJob(jobId, mapOf("status" to "processing"))
        return localVideoEnhancer.enhance(inputUri, type, jobId)
    }

    suspend fun updateJobStatus(jobId: String, status: String) {
        processingHistoryRepository.updateJob(jobId, mapOf("status" to status))
    }

    suspend fun handleResult(
        result: Result<File>, 
        isVideo: Boolean, 
        @Suppress("UNUSED_PARAMETER") typeName: String, 
        jobId: String,
        inputUri: Uri? = null
    ): Result<File> {
        return result.fold(
            onSuccess = { outputTempFile ->
                // On success: saves to gallery via existing MediaStoreSaver from Phase 4
                val displayName = "ClarityBoost_${System.currentTimeMillis()}.${if (isVideo) "mp4" else "jpg"}"
                
                val saveResult = if (isVideo) {
                    mediaStoreSaver.saveVideoToGallery(outputTempFile, displayName)
                } else {
                    mediaStoreSaver.saveImageToGallery(outputTempFile, displayName)
                }

                saveResult.fold(
                    onSuccess = { galleryUri ->
                        // On success: updates Firestore job document: status=completed, localEnhancedPath=galleryPath
                        processingHistoryRepository.updateJob(
                            jobId, 
                            mapOf(
                                "status" to "completed",
                                "localEnhancedPath" to galleryUri.toString()
                            )
                        )

                        // On success: sends local notification
                        notificationBuilder.buildEnhancementCompleteNotification(
                            jobId,
                            galleryUri.toString()
                        )

                        // On success: deletes temp cache file (output)
                        if (outputTempFile.exists()) {
                            outputTempFile.delete()
                        }
                        
                        // Delete temp input file
                        if (inputUri != null) {
                            cacheCleanupManager.cleanInputTempFile(inputUri)
                        }

                        Result.success(outputTempFile)
                    },
                    onFailure = { error ->
                        handleFailure(error, jobId)
                        Result.failure(error)
                    }
                )
            },
            onFailure = { error ->
                handleFailure(error, jobId)
                Result.failure(error)
            }
        )
    }

    private suspend fun handleFailure(error: Throwable, jobId: String) {
        // On failure: updates Firestore job: status=failed, logs to Crashlytics
        processingHistoryRepository.updateJob(
            jobId, 
            mapOf("status" to "failed", "errorMessage" to (error.message ?: "Unknown error"))
        )
        FirebaseCrashlytics.getInstance().recordException(error)
    }
}
