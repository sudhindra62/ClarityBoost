package com.clarityboost.app.domain.manager

import android.content.Context
import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.FileType
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.worker.ImageEnhancementWorker
import com.clarityboost.app.worker.VideoEnhancementWorker
import com.google.firebase.Timestamp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class StagedImageInfo(
    val file: File,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val format: String
)

data class SubmissionResult(
    val jobId: String,
    val workId: UUID
)

data class EnhancementSubmissionRequest(
    val userId: String,
    val inputUri: Uri,
    val fileType: FileType,
    val enhancementType: EnhancementType,
    val videoEnhancementType: VideoEnhancementType = VideoEnhancementType.AUTO,
    val isPremium: Boolean = false,
    val forceAdCredit: Boolean = false,
    val rewardToken: String? = null,
    val freePassReason: String? = null,
    val featureId: String? = null
)

@Singleton
class EnhancementSubmissionService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val creditManager: CreditManager,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val workManager: WorkManager,
    private val workStateRepository: WorkStateRepository
) {
    companion object {
        const val GLOBAL_IMAGE_INFERENCE_QUEUE = "clarityboost_image_inference_queue"
        const val GLOBAL_VIDEO_INFERENCE_QUEUE = "clarityboost_video_inference_queue"
    }

    private val isSubmitting = AtomicBoolean(false)

    fun tryAcquireSubmissionLock(): Boolean {
        return isSubmitting.compareAndSet(false, true)
    }

    fun releaseSubmissionLock() {
        isSubmitting.set(false)
    }

    suspend fun submitEnhancement(request: EnhancementSubmissionRequest): Result<SubmissionResult> {
        if (!tryAcquireSubmissionLock()) {
            return Result.failure(IllegalStateException("A submission is already in progress"))
        }
        var stagedFilePath: String? = null
        return try {
            val isVideo = request.fileType == FileType.VIDEO
            val resolvedFeatureId = if (!isVideo) {
                val fId = request.featureId ?: request.enhancementType.featureId
                val descriptor = com.clarityboost.app.ai.EnhancementRegistry.FEATURES[fId]
                    ?: return Result.failure(IllegalArgumentException("Unknown enhancement featureId: '$fId'"))
                
                if (request.featureId != null && request.enhancementType.featureId != fId) {
                    if (descriptor.enhancementType != request.enhancementType) {
                        return Result.failure(IllegalArgumentException("Feature mismatch: featureId '$fId' does not match enhancementType '${request.enhancementType.name}'"))
                    }
                }

                if (descriptor.status == com.clarityboost.app.ai.FeatureCapabilityStatus.PLANNED_PHASE6) {
                    return Result.failure(UnsupportedOperationException("Enhancement feature '$fId' is scheduled for Phase 6 and cannot be executed."))
                }
                fId
            } else {
                null
            }

            // 1. Validate Input URI accessibility and non-empty status before charging credit
            validateInputUri(request.inputUri).getOrElse { error ->
                return Result.failure(error)
            }

            val jobId = UUID.randomUUID().toString()
            if (isVideo && request.inputUri.scheme.equals("content", ignoreCase = true)) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        request.inputUri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
            }

            // 2. Durable input staging to persistent private files dir (never touches user's Gallery image)
            var stagedInfo: StagedImageInfo? = null
            if (!isVideo) {
                val stageResult = stageInputImage(request.inputUri, jobId)
                if (stageResult.isFailure) {
                    return Result.failure(stageResult.exceptionOrNull() ?: Exception("Failed to stage input image"))
                }
                stagedInfo = stageResult.getOrThrow()
                stagedFilePath = stagedInfo.file.absolutePath
            }

            // 3. Atomic credit deduction and remote reservation (audited for all entitlement types)
            val atomicResult = creditManager.deductAndCreateJobAtomic(
                userId = request.userId,
                jobId = jobId,
                fileUrl = request.inputUri.toString(),
                fileType = request.fileType.name,
                enhancementType = if (isVideo) request.videoEnhancementType.name else request.enhancementType.name,
                fileSizeBytes = stagedInfo?.fileSizeBytes ?: 0L,
                isPremiumEntitlement = request.isPremium,
                forceAdCredit = request.forceAdCredit,
                rewardToken = request.rewardToken,
                freePassReason = request.freePassReason
            )
            if (atomicResult.isFailure) {
                cleanupStagedFile(stagedFilePath)
                return Result.failure(atomicResult.exceptionOrNull() ?: Exception("Credit deduction failed"))
            }
            val deduction = atomicResult.getOrThrow()

            // 4. Persist to local Room database (Offline-First Source of Truth)
            val historyJob = ProcessingHistory(
                jobId = jobId,
                userId = request.userId,
                status = "queued",
                fileType = request.fileType.name,
                enhancementType = if (isVideo) request.videoEnhancementType.name else request.enhancementType.name,
                isLocalJob = true,
                originalLocalUri = request.inputUri.toString(),
                fileSizeBytes = stagedInfo?.fileSizeBytes ?: 0L,
                createdAt = Timestamp.now(),
                creditsUsed = deduction.creditsDeducted,
                creditBucket = deduction.bucket
            )

            val createResult = processingHistoryRepository.createJob(historyJob)
            if (createResult.isFailure) {
                cleanupStagedFile(stagedFilePath)
                if (deduction.creditsDeducted > 0) {
                    creditManager.rollbackDeduction(request.userId, jobId, deduction.creditsDeducted, deduction.bucket)
                }
                return Result.failure(createResult.exceptionOrNull() ?: Exception("Local job creation failed"))
            }

            // 5. Build WorkRequest
            val workRequest = if (!isVideo) {
                val constraints = androidx.work.Constraints.Builder()
                    .setRequiresStorageNotLow(true)
                    .build()
                OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                    .setInputData(workDataOf(
                        "jobId" to jobId,
                        "inputUri" to request.inputUri.toString(),
                        "stagedInputPath" to (stagedFilePath ?: ""),
                        "enhancementType" to request.enhancementType.name,
                        "featureId" to (resolvedFeatureId ?: request.enhancementType.featureId)
                    ))
                    .addTag("enhancement_$jobId")
                    .addTag("clarityboost_inference")
                    .addTag(GLOBAL_IMAGE_INFERENCE_QUEUE)
                    .setConstraints(constraints)
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
            } else {
                OneTimeWorkRequestBuilder<VideoEnhancementWorker>()
                    .setInputData(workDataOf(
                        "jobId" to jobId,
                        "inputUri" to request.inputUri.toString(),
                        "videoEnhancementType" to request.videoEnhancementType.name
                    ))
                    .addTag("enhancement_$jobId")
                    .addTag(GLOBAL_VIDEO_INFERENCE_QUEUE)
                    .build()
            }

            // 6. Save WorkId mapping
            workStateRepository.saveWorkIdForJob(jobId, workRequest.id)

            // 7. Enqueue independent unique work request to eliminate chained failure cascade
            val operation = workManager.enqueueUniqueWork(
                "enhancement_$jobId",
                ExistingWorkPolicy.KEEP,
                workRequest
            )

            val operationSuccess = withContext(Dispatchers.IO) {
                try {
                    operation.result.get()
                    true
                } catch (e: Exception) {
                    android.util.Log.e("ClarityBoostAI", "Enqueue operation failed for jobId=$jobId", e)
                    false
                }
            }

            if (!operationSuccess) {
                cleanupStagedFile(stagedFilePath)
                processingHistoryRepository.updateJobStatus(
                    jobId = jobId,
                    status = "failed",
                    errorMessage = "Failed to enqueue in global inference queue"
                )
                if (deduction.creditsDeducted > 0) {
                    creditManager.rollbackDeduction(request.userId, jobId, deduction.creditsDeducted, deduction.bucket)
                }
                return Result.failure(Exception("Failed to enqueue in WorkManager global queue"))
            }

            android.util.Log.i("ClarityBoostAI", "Enqueued independent work enhancement_$jobId workId=${workRequest.id}")
            Result.success(SubmissionResult(jobId, workRequest.id))
        } catch (e: Exception) {
            cleanupStagedFile(stagedFilePath)
            Result.failure(e)
        } finally {
            releaseSubmissionLock()
        }
    }

    private fun cleanupStagedFile(path: String?) {
        if (!path.isNullOrBlank()) {
            try {
                val f = File(path)
                if (f.exists()) f.delete()
            } catch (_: Exception) {}
        }
    }

    private suspend fun stageInputImage(inputUri: Uri, jobId: String): Result<StagedImageInfo> = withContext(Dispatchers.IO) {
        val mimeType = try { context.contentResolver.getType(inputUri) } catch (_: Exception) { null }
        val extension = when {
            mimeType?.contains("png", ignoreCase = true) == true || inputUri.path?.endsWith(".png", ignoreCase = true) == true -> "png"
            mimeType?.contains("webp", ignoreCase = true) == true || inputUri.path?.endsWith(".webp", ignoreCase = true) == true -> "webp"
            else -> "jpg"
        }
        val format = when (extension) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val stagingDir = File(context.filesDir, "staged_inputs").apply { mkdirs() }
        val partFile = File(stagingDir, "${jobId}_${System.currentTimeMillis()}.part")
        val finalStagedFile = File(stagingDir, "$jobId.$extension")

        try {
            var totalBytesCopied = 0L
            val inputStream = if (inputUri.scheme.equals("file", ignoreCase = true)) {
                val f = File(inputUri.path ?: "")
                if (!f.exists() || !f.canRead() || f.length() <= 0L) {
                    throw IllegalArgumentException("Input file does not exist, cannot be read, or is empty: ${f.absolutePath}")
                }
                f.inputStream()
            } else {
                context.contentResolver.openInputStream(inputUri)
                    ?: throw IllegalArgumentException("Cannot open input stream from URI: $inputUri")
            }

            inputStream.use { input ->
                partFile.outputStream().use { output ->
                    val header = ByteArray(12)
                    var headerRead = 0
                    while (headerRead < 12) {
                        val r = input.read(header, headerRead, 12 - headerRead)
                        if (r == -1) break
                        headerRead += r
                    }
                    if (headerRead < 3) {
                        throw IllegalArgumentException("Input image file is truncated or empty")
                    }
                    val isPng = headerRead >= 8 && (header[0].toInt() and 0xFF) == 0x89 && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
                    val isJpg = headerRead >= 3 && (header[0].toInt() and 0xFF) == 0xFF && (header[1].toInt() and 0xFF) == 0xD8 && (header[2].toInt() and 0xFF) == 0xFF
                    val isWebp = headerRead >= 12 && header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() && header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() && header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()

                    if (!isPng && !isJpg && !isWebp) {
                        throw IllegalArgumentException("Unsupported or corrupted image format")
                    }

                    output.write(header, 0, headerRead)
                    totalBytesCopied += headerRead

                    val buffer = ByteArray(16384)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesCopied += bytesRead
                    }
                    output.flush()
                }
            }

            if (!partFile.exists() || totalBytesCopied <= 0L || partFile.length() != totalBytesCopied) {
                partFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Staged file copy was incomplete or empty (copied $totalBytesCopied bytes)"))
            }

            val boundsOptions = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeFile(partFile.absolutePath, boundsOptions)
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                partFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Input image file is corrupted or in an unsupported format"))
            }

            // Atomic rename of verified .part file to final staged file
            if (finalStagedFile.exists()) finalStagedFile.delete()
            val renamed = partFile.renameTo(finalStagedFile)
            if (!renamed) {
                partFile.copyTo(finalStagedFile, overwrite = true)
                partFile.delete()
            }

            Result.success(StagedImageInfo(
                file = finalStagedFile,
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                fileSizeBytes = totalBytesCopied,
                format = format
            ))
        } catch (e: Exception) {
            if (partFile.exists()) partFile.delete()
            Result.failure(IllegalArgumentException("Failed to stage input image: ${e.message}", e))
        }
    }

    private suspend fun validateInputUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val scheme = uri.scheme
            if (scheme.isNullOrBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Invalid URI scheme"))
            }
            if (scheme.equals("file", ignoreCase = true)) {
                val file = File(uri.path ?: "")
                if (!file.exists() || !file.canRead() || file.length() <= 0L) {
                    return@withContext Result.failure(IllegalArgumentException("File does not exist or is empty"))
                }
                return@withContext Result.success(Unit)
            }

            val stream = try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                return@withContext Result.failure(IllegalArgumentException("Cannot access input URI: ${e.message}", e))
            } ?: return@withContext Result.failure(IllegalArgumentException("Input URI is inaccessible: $uri"))

            val hasData = stream.use {
                it.available() > 0 || it.read() != -1
            }
            if (hasData) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalArgumentException("Input URI is empty or inaccessible: $uri"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Failed to validate input image: ${e.message}", e))
        }
    }
}
