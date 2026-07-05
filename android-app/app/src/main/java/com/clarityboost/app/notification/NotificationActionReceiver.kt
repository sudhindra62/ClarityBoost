package com.clarityboost.app.notification

import android.app.DownloadManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.worker.UploadWorker

class NotificationActionReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DOWNLOAD -> {
                val url = intent.getStringExtra(EXTRA_URL) ?: return
                val jobId = intent.getStringExtra(EXTRA_JOB_ID) ?: "enhanced_image"
                downloadImage(context, url, jobId)
                
                // Close system dialogs (notification panel)
                val closeIntent = Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
                context.sendBroadcast(closeIntent)
            }
            ACTION_RETRY_JOB -> {
                val jobId = intent.getStringExtra(EXTRA_JOB_ID) ?: return
                val fileUri = intent.getStringExtra(EXTRA_FILE_URI) ?: return
                
                val inputData = workDataOf(
                    "fileUri" to fileUri,
                    "jobId" to jobId
                )
                
                val uploadWorkRequest = OneTimeWorkRequestBuilder<UploadWorker>()
                    .setInputData(inputData)
                    .build()
                
                WorkManager.getInstance(context).enqueue(uploadWorkRequest)
                Toast.makeText(context, "Retrying job $jobId", Toast.LENGTH_SHORT).show()
                
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (notificationId != -1) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.cancel(notificationId)
                }

                val closeIntent = Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
                context.sendBroadcast(closeIntent)
            }
            ACTION_DISMISS_PROMO -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (notificationId != -1) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.cancel(notificationId)
                }
                
                // In a real app, update Firestore or DataStore to mark promo as seen
                Toast.makeText(context, "Promo dismissed", Toast.LENGTH_SHORT).show()

                val closeIntent = Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
                context.sendBroadcast(closeIntent)
            }
        }
    }

    private fun downloadImage(context: Context, url: String, jobId: String) {
        try {
            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Downloading Enhanced Image")
                .setDescription("ClarityBoost Enhancement")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "ClarityBoost_$jobId.jpg")
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            
            downloadManager.enqueue(request)
            Toast.makeText(context, "Download started...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Download failed", Toast.LENGTH_SHORT).show()
        }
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
