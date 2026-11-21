package com.clarityboost.app.pipeline

import android.content.Context
import android.net.Uri
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.utils.MediaStoreSaver
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.firstOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalProcessingPipeline @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val mediaStoreSaver: MediaStoreSaver,
    private val notificationBuilder: NotificationBuilder,
    private val creditManager: CreditManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context
) {
    private val aiLogTag = "ClarityBoostAI"
    private val refundPrefs by lazy {
        try {
            context.getSharedPreferences("clarityboost_refund_idempotency", Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun onJobStarted(jobId: String) {
        historyRepo.updateJobStatus(jobId, "processing")
        cleanupStaleCacheFiles(setOf(jobId))
        android.util.Log.i(aiLogTag, "Job status transitioned to processing jobId=$jobId")
    }

    suspend fun onJobProgress(jobId: String, progress: Int) {
        historyRepo.updateJob(jobId, mapOf("progress" to progress))
    }

    suspend fun onImageComplete(jobId: String, outputFile: File, durationMs: Long? = null): Uri {
        if (!outputFile.exists() || !outputFile.canRead() || outputFile.length() == 0L) {
            val err = "Generated output file is missing, unreadable, or empty (size=${outputFile.length()})"
            throw java.io.IOException(err)
        }

        // Validate decodable image dimensions and integrity
        val options = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        try {
            android.graphics.BitmapFactory.decodeFile(outputFile.absolutePath, options)
        } catch (e: Exception) {
            throw java.io.IOException("Generated output file is not a valid decodable image: ${e.message}", e)
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            val err = "Generated output file is not a valid decodable image (width=${options.outWidth}, height=${options.outHeight})"
            throw java.io.IOException(err)
        }
        val resultW = options.outWidth
        val resultH = options.outHeight
        val resultBytes = outputFile.length()

        // Determine matching file extension and display name without lossy conversion
        val extension = if (outputFile.extension.equals("png", true)) "png" else "jpg"
        val displayName = "enhanced_${jobId}.${extension}"

        // Stage 10: MediaStore gallery insertion
        val tStage10Start = System.currentTimeMillis()
        val galleryResult = mediaStoreSaver.saveImageToGallery(outputFile, displayName)
        val stage10Ms = System.currentTimeMillis() - tStage10Start
        val galleryUri = galleryResult.getOrElse { error ->
            android.util.Log.e(aiLogTag, "Output save failed jobId=$jobId reason=${error.message}", error)
            throw error
        } ?: throw java.io.IOException("MediaStore save returned null URI")
        android.util.Log.i("ClarityBoostPerf", "STAGE_10_MEDIASTORE_SAVE durationMs=$stage10Ms uri=$galleryUri format=$extension")
        android.util.Log.i(aiLogTag, "Output save succeeded jobId=$jobId uri=$galleryUri format=$extension")
        
        // Stage 11: History & database persistence
        val tStage11Start = System.currentTimeMillis()
        val persistResult = historyRepo.markJobCompleted(
            jobId = jobId,
            localEnhancedPath = galleryUri.toString(),
            resultWidth = resultW,
            resultHeight = resultH,
            resultFileSizeBytes = resultBytes,
            processingTimeMs = durationMs,
            completedAt = System.currentTimeMillis()
        )
        persistResult.getOrThrow()
        val stage11Ms = System.currentTimeMillis() - tStage11Start
        android.util.Log.i("ClarityBoostPerf", "STAGE_11_DATABASE_PERSISTENCE durationMs=$stage11Ms jobId=$jobId")
        
        // Send notification ONLY after confirmed database persistence
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)
        
        // Delete cache working files safely ONLY after confirmed database persistence
        try {
            outputFile.delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
        } catch (_: Exception) {}
        return galleryUri
    }

    suspend fun onVideoComplete(jobId: String, outputFile: File): Uri {
        if (!outputFile.exists() || !outputFile.canRead() || outputFile.length() == 0L) {
            val err = "Generated video output file is missing, unreadable, or empty (size=${outputFile.length()})"
            throw java.io.IOException(err)
        }

        val galleryResult = mediaStoreSaver.saveVideoToGallery(outputFile, "enhanced_video_$jobId")
        val galleryUri = galleryResult.getOrElse { error ->
            android.util.Log.e(aiLogTag, "Video output save failed jobId=$jobId reason=${error.message}", error)
            throw error
        } ?: throw java.io.IOException("MediaStore save returned null URI for video")

        // Update Room DB status to completed atomically with error checking
        val persistResult = historyRepo.markJobCompleted(
            jobId = jobId,
            localEnhancedPath = galleryUri.toString(),
            resultWidth = null,
            resultHeight = null,
            resultFileSizeBytes = outputFile.length(),
            processingTimeMs = null,
            completedAt = System.currentTimeMillis()
        )
        persistResult.getOrThrow()

        // Send completion notification only after successful export and persistence
        notificationBuilder.buildEnhancementCompleteNotification(jobId, null, null)

        // Delete temporary files safely ONLY after confirmed persistence
        try {
            outputFile.delete()
            File(context.cacheDir, "video_in").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
            File(context.cacheDir, "video_out").listFiles()?.forEach { if (it.name.contains(jobId)) it.delete() }
        } catch (_: Exception) {}

        return galleryUri
    }

    suspend fun onJobCancelled(jobId: String, reason: String = "Enhancement cancelled"): Boolean {
        return handleJobTermination(jobId, "cancelled", reason)
    }

    suspend fun onJobFailed(jobId: String, error: String): Boolean {
        return handleJobTermination(jobId, "failed", error)
    }

    private suspend fun handleJobTermination(jobId: String, status: String, message: String): Boolean {
        historyRepo.updateJobStatus(jobId, status, errorMessage = message)

        val job = try {
            historyRepo.observeJob(jobId)?.firstOrNull()
        } catch (_: Throwable) {
            null
        }

        // Durable idempotency: check persistent storage across process death and Room entity state
        val alreadyRefundedLocally = (refundPrefs?.getBoolean("refunded_$jobId", false) == true) || (job?.creditRefunded == true)
        var refundSuccess = false

        if (!alreadyRefundedLocally) {
            val targetUserId = job?.userId?.takeIf { it.isNotBlank() && it != "guest" && it != "guest_user" }
            val creditsUsed = job?.creditsUsed ?: 0

            if (targetUserId != null && creditsUsed > 0) {
                val refundResult = creditManager.refundCredit(userId = targetUserId, jobId = jobId)
                if (refundResult.isSuccess) {
                    val wasRefunded = refundResult.getOrDefault(true)
                    if (wasRefunded) {
                        refundSuccess = true
                        refundPrefs?.edit()?.putBoolean("refunded_$jobId", true)?.apply()
                        historyRepo.updateJob(jobId, mapOf("creditRefunded" to true))
                        android.util.Log.i(aiLogTag, "Credit successfully refunded on $status for user=$targetUserId on job=$jobId")
                    } else {
                        // Backend confirmed this job was already refunded
                        refundPrefs?.edit()?.putBoolean("refunded_$jobId", true)?.apply()
                        historyRepo.updateJob(jobId, mapOf("creditRefunded" to true))
                        android.util.Log.i(aiLogTag, "Job $jobId was already refunded in backend; suppressing second refund")
                    }
                } else {
                    // Refund attempt failed; do NOT record as refunded, allowing retry on recovery
                    android.util.Log.w(aiLogTag, "Credit refund attempt failed on $status for job=$jobId: ${refundResult.exceptionOrNull()?.message}")
                }
            } else {
                android.util.Log.i(aiLogTag, "Job $jobId targetUserId=$targetUserId creditsUsed=$creditsUsed; skipping refund")
            }
        } else {
            android.util.Log.i(aiLogTag, "Refund already processed for jobId=$jobId; skipping duplicate refund")
        }

        // Suppress failure notification if job was cancelled
        if (status != "cancelled") {
            notificationBuilder.buildEnhancementFailedNotification(jobId, message)
        }

        try {
            File(context.cacheDir, "enhanced/${jobId}.png").delete()
            File(context.cacheDir, "enhanced/${jobId}.jpg").delete()
        } catch (_: Exception) {}
        return refundSuccess
    }

    suspend fun cleanupStaleCacheFiles(activeJobIds: Set<String> = emptySet()) {
        try {
            val liveActiveJobIds = try {
                val activeResult = historyRepo.getActiveJobIds()
                if (activeResult.isFailure) {
                    android.util.Log.w(aiLogTag, "Failed to query active job IDs from Room; preserving all staged files", activeResult.exceptionOrNull())
                    null
                } else {
                    (activeJobIds + activeResult.getOrDefault(emptyList())).toSet()
                }
            } catch (e: Exception) {
                android.util.Log.w(aiLogTag, "Exception querying active job IDs for staging cleanup; preserving all staged files", e)
                null
            }

            val enhancedDir = File(context.cacheDir, "enhanced")
            if (enhancedDir.exists() && enhancedDir.isDirectory) {
                val now = System.currentTimeMillis()
                enhancedDir.listFiles()?.forEach { file ->
                    val isStale = (now - file.lastModified()) > 3600_000L
                    val matchesActive = liveActiveJobIds?.any { file.name.contains(it) } ?: true
                    if (isStale && !matchesActive) {
                        file.delete()
                    }
                }
            }

            // Only clean staged inputs if active jobs query succeeded (fail-safe)
            if (liveActiveJobIds != null) {
                val stagedDir = File(context.filesDir, "staged_inputs")
                if (stagedDir.exists() && stagedDir.isDirectory) {
                    val now = System.currentTimeMillis()
                    stagedDir.listFiles()?.forEach { file ->
                        val isPartFile = file.name.endsWith(".part")
                        val isStale = (now - file.lastModified()) > 86400_000L // 24 hours
                        val matchesActive = liveActiveJobIds.any { file.name.contains(it) }
                        if (isStale && !matchesActive && (!isPartFile || (now - file.lastModified()) > 3600_000L)) {
                            file.delete()
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    internal var userIdProvider: (() -> String?)? = null

    private fun getCurrentUserId(): String? {
        userIdProvider?.invoke()?.let { return it }
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Throwable) {
            null
        }
    }
}
