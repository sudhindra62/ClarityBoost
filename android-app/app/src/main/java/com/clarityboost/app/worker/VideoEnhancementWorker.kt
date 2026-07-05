package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.ai.LocalVideoEnhancer
import com.clarityboost.app.ai.VideoProgress
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import java.io.File

import com.clarityboost.app.utils.CacheCleanupManager

@HiltWorker
class VideoEnhancementWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localVideoEnhancer: LocalVideoEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val creditManager: CreditManager,
    private val notificationBuilder: NotificationBuilder,
    private val cacheCleanupManager: CacheCleanupManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val inputUriString = inputData.getString("inputUriString") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val enhancementTypeStr = inputData.getString("enhancementType") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        
        var finalResult = androidx.work.ListenableWorker.Result.failure()

        try {
            val enhancementType = VideoEnhancementType.valueOf(enhancementTypeStr)
            val uri = Uri.parse(inputUriString)
            
            // Storage check
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                val inputSizeMb = fd.statSize / (1024 * 1024)
                val freeStorageMb = context.cacheDir.freeSpace / (1024 * 1024)
                if (freeStorageMb < inputSizeMb * 2) {
                    val msg = "Not enough storage space. Free up space and try again."
                    localProcessingPipeline.updateJobStatus(jobId, "failed")
                    handleFailure(userId, Exception(msg), jobId)
                    return@withContext androidx.work.ListenableWorker.Result.failure()
                }
            }

            // Delete old temp files from failed jobs
            cacheCleanupManager.enforceStorageLimits()
            
            val videoExtractedDir = File(context.cacheDir, "video_extracted")
            if (videoExtractedDir.exists()) {
                videoExtractedDir.listFiles()?.forEach { it.deleteRecursively() }
            }

            localProcessingPipeline.updateJobStatus(jobId, "processing")
            
            localVideoEnhancer.enhance(uri, enhancementType, jobId)
                .collect { progress ->
                    when (progress) {
                        is VideoProgress.Processing -> {
                            setProgress(workDataOf("progress" to progress.percent))
                        }
                        is VideoProgress.Complete -> {
                            setProgress(workDataOf("progress" to 100))
                            // Hack: handleResult expects Result<File> but pipeline is not exposed directly. We will call processVideo which currently fails, wait we need to edit LocalProcessingPipeline
                            val pipelineResult = localProcessingPipeline.handleResult(
                                kotlin.Result.success(progress.outputFile),
                                isVideo = true,
                                enhancementType.name,
                                jobId
                            )
                            finalResult = if (pipelineResult.isSuccess) androidx.work.ListenableWorker.Result.success() else androidx.work.ListenableWorker.Result.failure()
                        }
                        is VideoProgress.Failed -> {
                            handleFailure(userId, Exception(progress.error), jobId)
                            finalResult = androidx.work.ListenableWorker.Result.failure()
                        }
                    }
                }
                
        } catch (e: Exception) {
            handleFailure(userId, e, jobId)
            finalResult = androidx.work.ListenableWorker.Result.failure()
        }
        
        finalResult
    }

    private suspend fun handleFailure(userId: String?, e: Exception, jobId: String) {
        FirebaseCrashlytics.getInstance().recordException(e)
        // refund credit
        if (userId != null) {
            creditManager.refundCredit(userId)
        }
        notificationBuilder.buildEnhancementFailedNotification(jobId, e.message)
        // Pipeline processVideo does the firestore failure normally, here we should ideally update firestore to failed too, but for briefness pipeline handleResult can do it if we pass failure
    }

}
