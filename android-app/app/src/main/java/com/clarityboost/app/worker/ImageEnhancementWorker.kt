package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.ai.LocalImageEnhancer
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.notification.NotificationBuilder
import com.clarityboost.app.pipeline.LocalProcessingPipeline
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class ImageEnhancementWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val localImageEnhancer: LocalImageEnhancer,
    private val localProcessingPipeline: LocalProcessingPipeline,
    private val creditManager: CreditManager,
    private val notificationBuilder: NotificationBuilder
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): androidx.work.ListenableWorker.Result = withContext(Dispatchers.IO) {
        val jobId = inputData.getString("jobId") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val inputUriString = inputData.getString("inputUriString") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val enhancementTypeStr = inputData.getString("enhancementType") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        
        try {
            val enhancementType = EnhancementType.valueOf(enhancementTypeStr)
            val uri = Uri.parse(inputUriString)
            
            setProgress(workDataOf("progress" to 0))
            
            // Calls LocalProcessingPipeline which internally calls LocalImageEnhancer.enhance()
            // saves to gallery, updates Firestore, and notifies
            val result = localProcessingPipeline.processImage(uri, enhancementType, jobId)
            
            setProgress(workDataOf("progress" to 50))
            
            result.fold(
                onSuccess = {
                    setProgress(workDataOf("progress" to 100))
                    androidx.work.ListenableWorker.Result.success()
                },
                onFailure = {
                    throw it
                }
            )
        } catch (e: Exception) {
            FirebaseCrashlytics.getInstance().recordException(e)
            
            if (userId != null) {
                creditManager.refundCredit(userId)
            }
            // Note: pipeline.processImage already marks job as failed in Firestore if it fails during processing.
            androidx.work.ListenableWorker.Result.failure()
        }
    }

    companion object {
        fun createWorkRequest(jobId: String, inputUriString: String, enhancementType: String): androidx.work.OneTimeWorkRequest {
            return androidx.work.OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                .setInputData(
                    workDataOf(
                        "jobId" to jobId,
                        "inputUriString" to inputUriString,
                        "enhancementType" to enhancementType
                    )
                )
                .setExpedited(androidx.work.OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
        }
    }
}
