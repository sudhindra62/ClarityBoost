package com.clarityboost.app.notification

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.worker.ImageEnhancementWorker

class NotificationActionReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DOWNLOAD -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return
                val jobId = intent.getStringExtra(EXTRA_JOB_ID) ?: "enhanced_image"
                downloadImage(context, url, jobId)
                
                // Close system dialogs (notification panel)
            }
            ACTION_RETRY_JOB -> {
                val jobId = intent.getStringExtra(EXTRA_JOB_ID) ?: return
                val fileUri = intent.getStringExtra(EXTRA_FILE_URI) ?: return
                
                val inputData = workDataOf(
                    "fileUri" to fileUri,
                    "jobId" to jobId
                )
                
                val retryWorkRequest = OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                    .setInputData(inputData)
                    .build()
                
                WorkManager.getInstance(context).enqueue(retryWorkRequest)
                Toast.makeText(context, "Retrying job $jobId", Toast.LENGTH_SHORT).show()
                
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (notificationId != -1) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.cancel(notificationId)
                }

            }
            ACTION_DISMISS_PROMO -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (notificationId != -1) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.cancel(notificationId)
                }
                
                // In a real app, update Firestore or DataStore to mark promo as seen
                Toast.makeText(context, "Promo dismissed", Toast.LENGTH_SHORT).show()

            }
        }
    }

    private fun downloadImage(context: Context, url: String, jobId: String) {
        // Zero-Image-Egress Policy: remote media download via system DownloadManager is decommissioned
        android.util.Log.w(
            "NotificationActionReceiver",
            "Rejected remote media download action under Zero-Image-Egress policy (jobId=$jobId)"
        )
        Toast.makeText(context, "Enhanced photos are saved directly on your device", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_DOWNLOAD = "com.clarityboost.app.ACTION_DOWNLOAD"
        const val ACTION_RETRY_JOB = "com.clarityboost.app.ACTION_RETRY_JOB"
        const val ACTION_DISMISS_PROMO = "com.clarityboost.app.ACTION_DISMISS_PROMO"
        const val EXTRA_URL = "extra_url"
        const val EXTRA_JOB_ID = "extra_job_id"
        const val EXTRA_FILE_URI = "extra_file_uri"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
