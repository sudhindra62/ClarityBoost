package com.clarityboost.app.worker

import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.enhancement.DeviceCapabilityManager
import com.clarityboost.app.data.enhancement.LocalImageEnhancer
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import java.io.File
import com.clarityboost.app.domain.manager.GlobalInferenceQueue

@HiltWorker
class ImageEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localImageEnhancer: LocalImageEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder,
    private val deviceCapabilityManager: DeviceCapabilityManager,
    private val analyticsManager: AnalyticsManager,
    private val globalInferenceQueue: GlobalInferenceQueue
) : CoroutineWorker(context, workerParams) {

    private val NOTIF_ID = 101
    private val aiLogTag = "ClarityBoostAI"
    private val perfLogTag = "ClarityBoostPerf"

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: return@withContext Result.failure()
        val stagedInputPath = inputData.getString("stagedInputPath")
        val enhancementTypeStr = inputData.getString("enhancementType")
        val rawFeatureId = inputData.getString("featureId")
        val inputUri = Uri.parse(inputUriString)

        // Resolve featureId and enhancementType strictly without blind fallback to AUTO
        val resolvedFeatureId: String
        val enhancementType: EnhancementType

        if (!rawFeatureId.isNullOrBlank()) {
            val descriptor = com.clarityboost.app.ai.EnhancementRegistry.FEATURES[rawFeatureId]
            if (descriptor == null) {
                val err = "Unknown enhancement featureId: '$rawFeatureId'"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            if (descriptor.status == com.clarityboost.app.ai.FeatureCapabilityStatus.PLANNED_PHASE6) {
                val err = "Enhancement feature '$rawFeatureId' is scheduled for Phase 6 and cannot be executed"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            resolvedFeatureId = rawFeatureId
            val enumFromStr = if (!enhancementTypeStr.isNullOrBlank()) {
                try { EnhancementType.valueOf(enhancementTypeStr) } catch (_: Exception) { null }
            } else null

            if (enumFromStr != null && enumFromStr.featureId != rawFeatureId && descriptor.enhancementType != enumFromStr) {
                val err = "Feature mismatch: featureId '$rawFeatureId' does not match enhancementType '$enhancementTypeStr'"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            enhancementType = enumFromStr ?: descriptor.enhancementType
        } else {
            // Legacy job fallback: rawFeatureId not present
            if (enhancementTypeStr.isNullOrBlank()) {
                val err = "Missing enhancementType and featureId in job parameters"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            val parsedType = try {
                EnhancementType.valueOf(enhancementTypeStr)
            } catch (e: Exception) {
                null
            }
            if (parsedType == null) {
                val err = "Unknown legacy enhancementType: '$enhancementTypeStr'"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            val descriptor = com.clarityboost.app.ai.EnhancementRegistry.FEATURES[parsedType.featureId]
            if (descriptor?.status == com.clarityboost.app.ai.FeatureCapabilityStatus.PLANNED_PHASE6) {
                val err = "Enhancement feature '${parsedType.featureId}' is scheduled for Phase 6 and cannot be executed"
                android.util.Log.e(aiLogTag, "Job $jobId rejection: $err")
                val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
            }
            enhancementType = parsedType
            resolvedFeatureId = parsedType.featureId
        }

        val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
        android.util.Log.i(aiLogTag, "Worker started jobId=$jobId notifId=$notifId type=${enhancementType.name} featureId=$resolvedFeatureId")

        try {
            // Stage 1: Input staging & URI resolution
            val tStage1Start = System.currentTimeMillis()
            val processUri: Uri
            if (!stagedInputPath.isNullOrBlank()) {
                val stagedFile = File(stagedInputPath)
                if (stagedFile.name.endsWith(".part") || !stagedFile.exists() || !stagedFile.canRead() || stagedFile.length() <= 0L) {
                    val err = "Staged input file missing, invalid, or incomplete (.part): $stagedInputPath"
                    android.util.Log.e(aiLogTag, "Job $jobId staging error: $err")
                    val refunded = localProcessingPipeline.onJobFailed(jobId, err)
                    return@withContext Result.failure(workDataOf("error" to err, "creditRefunded" to refunded))
                }
                processUri = Uri.fromFile(stagedFile)
            } else {
                processUri = inputUri
            }
            val stage1Ms = System.currentTimeMillis() - tStage1Start
            android.util.Log.i(perfLogTag, "STAGE_1_INPUT_STAGING durationMs=$stage1Ms jobId=$jobId uri=$processUri")
            if (isStopped || testStopReasonOverride != null) {
                checkAndHandleStopped(jobId)
            }

            // Update Room DB status to processing immediately
            localProcessingPipeline.onJobStarted(jobId)
            setForeground(createForegroundInfo("Preparing AI models...", notifId))
            setProgress(workDataOf("progress" to 10, "stage" to "Preparing AI models..."))

            // Stage 2: Model asset verification
            val tStage2Start = System.currentTimeMillis()
            val profile = deviceCapabilityManager.getProfile()
            val diagnostics = deviceCapabilityManager.getDiagnostics()
            val stage2Ms = System.currentTimeMillis() - tStage2Start
            android.util.Log.i(perfLogTag, "STAGE_2_MODEL_ASSET_VERIFICATION durationMs=$stage2Ms jobId=$jobId tier=${profile.tierLabel}")

            analyticsManager.logEvent(AnalyticsEvent.DeviceTierSelected(
                tier = profile.tier.name,
                tierLabel = profile.tierLabel,
                ramGb = (diagnostics["ram_gb"] as? Number)?.toFloat() ?: 4f,
                cpuCores = (diagnostics["cpu_cores"] as? Number)?.toInt() ?: 4,
                thermalState = diagnostics["thermal_state"]?.toString() ?: "UNKNOWN",
                batteryPercent = (diagnostics["battery_percent"] as? Number)?.toInt() ?: 100,
                hasGpu = (diagnostics["has_gpu"] as? Boolean) ?: false
            ))
            val startTime = System.currentTimeMillis()

            // Run exclusively under GlobalInferenceQueue to ensure sequential execution and failure isolation
            val progressScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            var lastReportedProgress = 0
            var lastReportedTime = 0L

            val cachedPng = File(applicationContext.cacheDir, "enhanced/${jobId}.png")
            val cachedJpg = File(applicationContext.cacheDir, "enhanced/${jobId}.jpg")
            val existingOutputFile = when {
                isValidDecodableImage(cachedPng) -> cachedPng
                isValidDecodableImage(cachedJpg) -> cachedJpg
                else -> {
                    if (cachedPng.exists()) cachedPng.delete()
                    if (cachedJpg.exists()) cachedJpg.delete()
                    null
                }
            }

            val enhanceResult: kotlin.Result<File> = if (existingOutputFile != null) {
                android.util.Log.i(aiLogTag, "Resuming from existing valid output file for jobId=$jobId at ${existingOutputFile.absolutePath}")
                progressScope.cancel()
                kotlin.Result.success(existingOutputFile)
            } else {
                try {
                    globalInferenceQueue.withInferenceLock(jobId) {
                        localImageEnhancer.enhance(
                            inputUri = processUri,
                            type = enhancementType,
                            jobId = jobId,
                            featureId = resolvedFeatureId,
                            isCancelled = { isStopped || testStopReasonOverride != null }
                        ) { progress, stage ->
                            if (!isStopped && testStopReasonOverride == null) {
                                setProgressAsync(workDataOf("progress" to progress, "stage" to stage))
                                val now = System.currentTimeMillis()
                                if (progress >= lastReportedProgress + 5 || now - lastReportedTime >= 500L || progress == 100) {
                                    lastReportedProgress = progress
                                    lastReportedTime = now
                                    progressScope.launch {
                                        try {
                                            localProcessingPipeline.onJobProgress(jobId, progress)
                                        } catch (_: Exception) {}
                                    }
                                    try {
                                        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                                        val notif = notificationBuilder.buildUploadProgressNotification(progress / 100f, stage)
                                        nm.notify(notifId, notif)
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    }
                } finally {
                    progressScope.cancel()
                }
            }

            if (isStopped || testStopReasonOverride != null) {
                checkAndHandleStopped(jobId)
            }

            if (enhanceResult.isSuccess) {
                val outputFile = enhanceResult.getOrThrow()
                val durationMs = System.currentTimeMillis() - startTime

                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                try {
                    applicationContext.contentResolver.openInputStream(processUri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                } catch (_: Exception) {}

                analyticsManager.logEvent(AnalyticsEvent.ProcessingCompleted(
                    enhancementType = enhancementType.name,
                    fileType = "image",
                    processingTimeMs = durationMs,
                    selectedTier = profile.tierLabel,
                    thermalStateAtStart = diagnostics["thermal_state"]?.toString() ?: "UNKNOWN",
                    inputMegapixels = (options.outWidth * options.outHeight / 1_000_000f)
                ))

                val galleryUri = try {
                    localProcessingPipeline.onImageComplete(jobId, outputFile, durationMs)
                } catch (error: Exception) {
                    val saveError = error.message ?: "Failed to save enhanced image to gallery"
                    android.util.Log.e(aiLogTag, "Worker failed while saving output jobId=$jobId reason=$saveError (attempt=$runAttemptCount)", error)
                    if (runAttemptCount < 3) {
                        android.util.Log.w(aiLogTag, "Retrying finalization for jobId=$jobId; retaining output and staged files")
                        return@withContext Result.retry()
                    }
                    val refunded = localProcessingPipeline.onJobFailed(jobId, saveError)
                    return@withContext Result.failure(workDataOf("error" to saveError, "creditRefunded" to refunded))
                }
                // Delete staged input ONLY after confirmed persistence in onImageComplete
                if (!stagedInputPath.isNullOrBlank()) {
                    try {
                        val staged = File(stagedInputPath)
                        if (staged.exists()) staged.delete()
                    } catch (_: Exception) {}
                }
                setProgress(workDataOf("progress" to 100, "stage" to "Done!"))
                android.util.Log.i(aiLogTag, "Worker completed jobId=$jobId durationMs=$durationMs")
                return@withContext Result.success(workDataOf("jobId" to jobId, "galleryUri" to galleryUri.toString()))
            } else {
                val error = enhanceResult.exceptionOrNull() ?: Exception("Enhancement failed")
                if (error is CancellationException) {
                    throw error
                }
                val errorMsg = error.message ?: "Enhancement failed"
                android.util.Log.e(aiLogTag, "Worker failed jobId=$jobId reason=$errorMsg", error)
                val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
                if (!stagedInputPath.isNullOrBlank()) {
                    try {
                        val staged = File(stagedInputPath)
                        if (staged.exists()) staged.delete()
                    } catch (_: Exception) {}
                }
                return@withContext Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
            }
        } catch (e: CancellationException) {
            val reason = getSafeStopReason()
            if ((reason == androidx.work.WorkInfo.STOP_REASON_CANCELLED_BY_APP || reason == androidx.work.WorkInfo.STOP_REASON_USER)) {
                android.util.Log.w(aiLogTag, "Worker explicitly cancelled by user jobId=$jobId")
                try {
                    localProcessingPipeline.onJobCancelled(jobId, "Enhancement cancelled by user")
                    if (!stagedInputPath.isNullOrBlank()) {
                        val f = File(stagedInputPath)
                        if (f.exists()) f.delete()
                    }
                } catch (_: Exception) {}
            } else {
                android.util.Log.w(aiLogTag, "Worker stopped by system interruption (stopReason=$reason) jobId=$jobId; staged input preserved for retry")
            }
            throw e
        } catch (e: OutOfMemoryError) {
            android.util.Log.e(aiLogTag, "Worker encountered fatal OutOfMemoryError jobId=$jobId", e)
            System.gc()
            val refunded = try {
                localProcessingPipeline.onJobFailed(jobId, "Out of memory during enhancement")
            } catch (_: Throwable) { false }
            if (!stagedInputPath.isNullOrBlank()) {
                try {
                    val staged = File(stagedInputPath)
                    if (staged.exists()) staged.delete()
                } catch (_: Exception) {}
            }
            Result.failure(workDataOf("error" to "Device ran out of memory during enhancement", "creditRefunded" to refunded))
        } catch (e: Exception) {
            val errorMsg = e.message ?: "Unexpected failure during enhancement"
            android.util.Log.e(aiLogTag, "Worker crashed unexpectedly jobId=$jobId reason=$errorMsg", e)
            val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
            if (!stagedInputPath.isNullOrBlank()) {
                try {
                    val staged = File(stagedInputPath)
                    if (staged.exists()) staged.delete()
                } catch (_: Exception) {}
            }
            Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
        } finally {
            try {
                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(notifId)
            } catch (_: Exception) {}
        }
    }

    @androidx.annotation.VisibleForTesting
    internal var testStopReasonOverride: Int? = null

    private fun getSafeStopReason(): Int {
        testStopReasonOverride?.let { return it }
        return try {
            androidx.work.ListenableWorker::class.java.methods
                .firstOrNull { it.name == "getStopReason" }
                ?.invoke(this) as? Int ?: -256
        } catch (_: Throwable) {
            -256
        }
    }

    private fun checkAndHandleStopped(jobId: String) {
        val reason = getSafeStopReason()
        val isExplicitCancellation = (reason == androidx.work.WorkInfo.STOP_REASON_CANCELLED_BY_APP || reason == androidx.work.WorkInfo.STOP_REASON_USER)
        if (isExplicitCancellation) {
            throw CancellationException("Enhancement cancelled by user")
        } else {
            throw CancellationException("Worker interrupted by system (stopReason=$reason)")
        }
    }

    internal fun isValidDecodableImage(file: File): Boolean = Companion.isValidDecodableImage(file)

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val jobId = inputData.getString("jobId") ?: "default"
        val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 1000
        return createForegroundInfo("Enhancing your image...", notifId)
    }

    private fun createForegroundInfo(text: String, notifId: Int = NOTIF_ID): ForegroundInfo {
        val notification = notificationBuilder.buildUploadProgressNotification(0f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    companion object {
        private const val DEFAULT_NOTIF_ID = 101

        fun isValidDecodableImage(file: File): Boolean {
            if (!file.exists() || file.length() < 16L) return false

            // Read leading bytes to detect magic signatures
            val header = ByteArray(12)
            val bytesRead = try {
                file.inputStream().use { it.read(header) }
            } catch (_: Throwable) {
                return false
            }
            if (bytesRead < 4) return false

            val isPng = header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()
            val isWebp = bytesRead >= 12 && header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                    header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
                    header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                    header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()

            if (!isPng && !isJpeg && !isWebp) {
                return false
            }

            // 1. Inspect image header and bounds
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            try {
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            } catch (_: Throwable) {
                return false
            }

            val outW = boundsOpts.outWidth
            val outH = boundsOpts.outHeight

            // Must have valid, reasonable dimensions (e.g. 16px to 16384px)
            if (outW < 16 || outW > 16384 || outH < 16 || outH > 16384) {
                return false
            }

            // 2. Sampled actual pixel decode: verifies the payload is complete and not truncated
            val maxDim = maxOf(outW, outH)
            val sampleSize = maxOf(1, maxDim / 128)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }

            var sampleBitmap: Bitmap? = null
            return try {
                sampleBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
                sampleBitmap != null && sampleBitmap.width > 0 && sampleBitmap.height > 0
            } catch (_: Throwable) {
                false
            } finally {
                sampleBitmap?.recycle()
            }
        }
    }
}
