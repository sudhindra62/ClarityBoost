package com.clarityboost.app.notification

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.clarityboost.app.worker.DailyCreditsWorker
import com.clarityboost.app.worker.IdleReminderWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalNotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun scheduleDailyCreditsReminder() {
        val currentDate = Calendar.getInstance()
        val dueDate = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }

        if (dueDate.before(currentDate)) {
            dueDate.add(Calendar.HOUR_OF_DAY, 24)
        }

        val timeDiff = dueDate.timeInMillis - currentDate.timeInMillis
        
        val periodicWorkRequest = PeriodicWorkRequestBuilder<DailyCreditsWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(timeDiff, TimeUnit.MILLISECONDS)
            .addTag("daily_credits_reminder")
            .build()
            
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "DailyCreditsReminder",
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicWorkRequest
        )
    }

    fun scheduleIdleReminder() {
        val idleWorkRequest = OneTimeWorkRequestBuilder<IdleReminderWorker>()
            .setInitialDelay(3, TimeUnit.DAYS)
            .addTag("idle_reminder")
            .build()
            
        WorkManager.getInstance(context).enqueueUniqueWork(
            "IdleReminder",
            ExistingWorkPolicy.REPLACE,
            idleWorkRequest
        )
    }
    
    fun cancelIdleReminder() {
        WorkManager.getInstance(context).cancelUniqueWork("IdleReminder")
    }

    fun scheduleUploadProgressNotification(jobId: String, workerId: java.util.UUID) {
        val workManager = WorkManager.getInstance(context)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            workManager.getWorkInfoByIdFlow(workerId).collect { workInfo ->
                if (workInfo != null) {
                    val progress = workInfo.progress.getFloat("progress", 0f)
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                    val uploadNotificationManager = UploadProgressNotificationManager(context)
                    
                    when (workInfo.state) {
                        androidx.work.WorkInfo.State.RUNNING -> {
                            // Update progress
                            val notification = uploadNotificationManager.buildUploadProgressNotification(progress, "Image_$jobId")
                            notificationManager.notify(workerId.hashCode(), notification)
                        }
                        androidx.work.WorkInfo.State.SUCCEEDED -> {
                            val notification = uploadNotificationManager.buildUploadCompleteNotification("Image_$jobId")
                            notificationManager.notify(workerId.hashCode(), notification)
                        }
                        androidx.work.WorkInfo.State.FAILED -> {
                            val error = workInfo.outputData.getString("error") ?: "Upload failed"
                            val notification = uploadNotificationManager.buildUploadFailedNotification("Image_$jobId", error)
                            notificationManager.notify(workerId.hashCode(), notification)
                        }
                        else -> {
                            // Cancel notification or ignore
                        }
                    }
                }
            }
        }
    }
}
