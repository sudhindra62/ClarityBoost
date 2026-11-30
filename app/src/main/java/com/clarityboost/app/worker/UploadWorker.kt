package com.clarityboost.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.clarityboost.app.utils.UploadManager
import com.clarityboost.app.utils.StorageUsageTracker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import java.io.File

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val uploadManager: UploadManager,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageUsageTracker: StorageUsageTracker
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Zero-Image-Egress Policy: Media upload execution is permanently decommissioned.
        // User images, crops, embeddings, or enhanced outputs are never uploaded to any remote server or cloud bucket.
        val jobId = inputData.getString("jobId") ?: "unknown"
        android.util.Log.e("UploadWorker", "Media upload rejected: UploadWorker is permanently decommissioned under Zero-Image-Egress policy (jobId=$jobId)")
        return Result.failure(workDataOf("error" to "MEDIA_UPLOAD_DECOMMISSIONED_ZERO_IMAGE_EGRESS"))
    }

    private suspend fun updateJobStatus(jobId: String, userId: String, status: String, errorMsg: String?) {
        try {
            val updateData = mutableMapOf<String, Any>("status" to status)
            if (errorMsg != null) {
                updateData["error"] = errorMsg
            }
            firestore.collection("jobs").document(jobId).update(updateData).await()
        } catch (e: Exception) {
            // Document might not exist yet, so we set it
            val jobData = hashMapOf(
                "id" to jobId,
                "userId" to userId,
                "status" to status,
                "error" to (errorMsg ?: "Unknown error"),
                "createdAt" to com.google.firebase.Timestamp.now()
            )
            firestore.collection("jobs").document(jobId).set(jobData).await()
        }
    }

    override suspend fun getForegroundInfo(): androidx.work.ForegroundInfo {
        val jobId = inputData.getString("jobId") ?: "default"
        val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 2000
        return createForegroundInfo("Zero-Image-Egress policy check...", notifId)
    }

    private fun createForegroundInfo(text: String, notifId: Int): androidx.work.ForegroundInfo {
        val uploadNotificationManager = com.clarityboost.app.notification.UploadProgressNotificationManager(applicationContext)
        val notification = uploadNotificationManager.buildUploadProgressNotification(0f, text)
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            androidx.work.ForegroundInfo(notifId, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            androidx.work.ForegroundInfo(notifId, notification)
        }
    }
}
