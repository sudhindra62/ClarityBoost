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
        val jobId = inputData.getString("jobId") ?: return Result.failure()
        val fileUriString = inputData.getString("fileUri") ?: return Result.failure()
        val extension = inputData.getString("extension") ?: "jpg"
        
        val uri = Uri.parse(fileUriString)
        val userId = auth.currentUser?.uid ?: return Result.failure()
        
        val fileSizeBytes = uri.path?.let { File(it).length() } ?: 0L
        val storagePath = "originals/$userId/$jobId/original.$extension"

        return try {
            val notifId = (jobId.hashCode() and 0x7FFFFFFF) % 100000 + 2000
            setForeground(createForegroundInfo("Uploading original image...", notifId))
            setProgress(workDataOf("progress" to 0f))
            
            // Limit enforcement logic - fails work if limit exceeded
            val isPremium = firestore.collection("users").document(userId).get().await().getBoolean("isPremium") ?: false
            val storageLimit = if (isPremium) 5L * 1024 * 1024 * 1024 else 500L * 1024 * 1024
            val currentStorage = storageUsageTracker.getCloudStorageUsedOnce(userId)
            
            if (currentStorage + fileSizeBytes > storageLimit) {
                // Return failure with limit exceeded error so UI can show dialog
                updateJobStatus(jobId, userId, "UPLOAD_FAILED", "STORAGE_LIMIT_EXCEEDED")
                return Result.failure(workDataOf("error" to "STORAGE_LIMIT_EXCEEDED"))
            }

            // Wait for upload
            val result = uploadManager.uploadFile(jobId, uri, storagePath) { progress ->
                setProgressAsync(workDataOf("progress" to progress))
            }
            
            if (result.isSuccess) {
                // Update storage usage bytes in Firestore
                storageUsageTracker.updateCloudStorageUsed(userId, fileSizeBytes)

                // Create Firestore job document and trigger enhancement queue
                val downloadUrl = result.getOrNull()
                val jobData = hashMapOf(
                    "id" to jobId,
                    "userId" to userId,
                    "originalUrl" to downloadUrl,
                    "status" to "QUEUED",
                    "originalSizeBytes" to fileSizeBytes,
                    "softDeleted" to false,
                    "createdAt" to com.google.firebase.Timestamp.now()
                )
                
                firestore.collection("jobs").document(jobId).set(jobData).await()
                
                Result.success(workDataOf("downloadUrl" to downloadUrl))
            } else {
                updateJobStatus(jobId, userId, "UPLOAD_FAILED", result.exceptionOrNull()?.message)
                if (runAttemptCount < 3) {
                    Result.retry()
                } else {
                    Result.failure()
                }
            }
        } catch (e: Exception) {
            updateJobStatus(jobId, userId, "UPLOAD_FAILED", e.message)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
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
        return createForegroundInfo("Uploading original image...", notifId)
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
