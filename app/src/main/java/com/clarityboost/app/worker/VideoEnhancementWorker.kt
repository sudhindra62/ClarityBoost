package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.data.enhancement.LocalVideoEnhancer
import com.clarityboost.app.data.enhancement.VideoProgress
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.domain.manager.GlobalInferenceQueue
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.clarityboost.app.data.enhancement.ProcessingThrottler
import android.os.Build

@HiltWorker
class VideoEnhancementWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localVideoEnhancer: LocalVideoEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val notificationBuilder: NotificationBuilder,
    private val throttler: ProcessingThrottler,
    private val globalInferenceQueue: GlobalInferenceQueue
) : CoroutineWorker(context, workerParams) {

    private val NOTIF_ID = 102

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext Result.failure()
        val inputUriString = inputData.getString("inputUri") ?: inputData.getString("inputUriString") ?: return@withContext Result.failure()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val status = throttler.getThermalStatus()
            if (status == ProcessingThrottler.ThermalStatus.CRITICAL) {
                localProcessingPipeline.onJobFailed(jobId, "Device too hot, credit refunded")
                return@withContext Result.failure(workDataOf("error" to "Device critical thermal state"))
            }
        }
        val admitted = throttler.waitIfTooHot()
        if (!admitted) {
            android.util.Log.w("VideoEnhancementWorker", "Thermal admission timed out for video jobId=$jobId; rejecting with refund")
            localProcessingPipeline.onJobFailed(jobId, "Device too hot, credit refunded")
            return@withContext Result.failure(workDataOf("error" to "Device severe thermal state timed out"))
        }
        val threads = throttler.getProcessingThreadCount()

        val enhancementTypeStr = inputData.getString("videoEnhancementType") ?: inputData.getString("enhancementType") ?: "AUTO"
        val inputUri = Uri.parse(inputUriString)
        val enhancementType = runCatching { VideoEnhancementType.valueOf(enhancementTypeStr) }.getOrDefault(VideoEnhancementType.AUTO)
        
        setForeground(createForegroundInfo("Enhancing your video...", 0))
        setProgress(workDataOf("progress" to 0, "stage" to "Starting video enhancement..."))
        
        var finalResult = Result.failure()
        
        try {
            globalInferenceQueue.withInferenceLock(jobId) {
                localVideoEnhancer.enhance(inputUri, enhancementType, jobId, threads = threads).collect { progress ->
                    when (progress) {
                        is VideoProgress.Processing -> {
                            setProgress(workDataOf("progress" to progress.percent, "stage" to progress.message))
                            setForeground(createForegroundInfo(progress.message, progress.percent))
                        }
                        is VideoProgress.Complete -> {
                            try {
                                val galleryUri = localProcessingPipeline.onVideoComplete(jobId, progress.outputFile)
                                setProgress(workDataOf("progress" to 100, "stage" to "Done!"))
                                finalResult = Result.success(workDataOf("jobId" to jobId, "localPath" to galleryUri.toString(), "galleryUri" to galleryUri.toString()))
                            } catch (e: Exception) {
                                val errorMsg = e.message ?: "Failed to save enhanced video to gallery"
                                android.util.Log.e("VideoEnhancementWorker", "Failed to complete video job=$jobId reason=$errorMsg (attempt=$runAttemptCount)", e)
                                if (runAttemptCount < 3) {
                                    android.util.Log.w("VideoEnhancementWorker", "Retrying video finalization for jobId=$jobId; retaining output")
                                    finalResult = Result.retry()
                                } else {
                                    val refunded = localProcessingPipeline.onJobFailed(jobId, errorMsg)
                                    finalResult = Result.failure(workDataOf("error" to errorMsg, "creditRefunded" to refunded))
                                }
                            }
                        }
                        is VideoProgress.Failed -> {
                            localProcessingPipeline.onJobFailed(jobId, progress.error)
                            finalResult = Result.failure(workDataOf("error" to progress.error))
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            localProcessingPipeline.onJobCancelled(jobId, "Video processing cancelled")
            throw e
        } catch (e: Exception) {
            localProcessingPipeline.onJobFailed(jobId, e.message ?: "Video enhancement failed")
            return@withContext Result.failure(workDataOf("error" to (e.message ?: "Video enhancement failed")))
        }
        
        return@withContext finalResult
    }
    
    override suspend fun getForegroundInfo(): ForegroundInfo {
        return createForegroundInfo("Preparing video...", 0)
    }
    
    private fun createForegroundInfo(text: String, percent: Int): ForegroundInfo {
        val notification = notificationBuilder.buildUploadProgressNotification(percent / 100f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notification)
        }
    }
}
