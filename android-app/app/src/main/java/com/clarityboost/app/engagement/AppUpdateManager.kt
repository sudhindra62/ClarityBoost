package com.clarityboost.app.engagement

import android.app.Activity
import android.content.Context
import com.clarityboost.app.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.InstallStatus
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import com.clarityboost.app.R

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firestore: FirebaseFirestore
) {

    private val appUpdateManager = AppUpdateManagerFactory.create(context)
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val channelId = "app_update_progress"

    private val listener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val bytesDownloaded = state.bytesDownloaded()
                val totalBytesToDownload = state.totalBytesToDownload()
                val progress = if (totalBytesToDownload > 0) ((bytesDownloaded * 100) / totalBytesToDownload).toInt() else 0

                val builder = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle("Downloading App Update")
                    .setContentText("Progress: $progress%")
                    .setProgress(100, progress, false)
                    .setOngoing(true)

                // Create channel if needed
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    val channel = android.app.NotificationChannel(channelId, "Update Progress", NotificationManager.IMPORTANCE_LOW)
                    notificationManager.createNotificationChannel(channel)
                }

                notificationManager.notify("update_progress".hashCode(), builder.build())
            }
            InstallStatus.DOWNLOADED -> {
                notificationManager.cancel("update_progress".hashCode())
                
                val builder = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Update Ready")
                    .setContentText("An app update has been downloaded.")
                    .setAutoCancel(true)

                notificationManager.notify("update_downloaded".hashCode(), builder.build())
                
                // We could prompt user to restart for update
                appUpdateManager.completeUpdate()
            }
            else -> {
                notificationManager.cancel("update_progress".hashCode())
            }
        }
    }

    suspend fun checkForUpdates(activity: Activity) {
        try {
            appUpdateManager.registerListener(listener)
            // First check minimum required app version from remote config / firestore
            val configDoc = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                firestore.collection("app_config").document("versions").get().await()
            }
            val minimumAppVersion = configDoc.getLong("minimumAppVersion") ?: 0L

            val appUpdateInfoTask = appUpdateManager.appUpdateInfo

            appUpdateInfoTask.addOnSuccessListener { appUpdateInfo ->
                if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                    
                    val currentVersion = BuildConfig.VERSION_CODE
                    
                    if (currentVersion < minimumAppVersion && appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                        // Force update
                        appUpdateManager.startUpdateFlow(
                            appUpdateInfo,
                            activity,
                            AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                        )
                    } else if (appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                        // Flexible update
                        appUpdateManager.startUpdateFlow(
                            appUpdateInfo,
                            activity,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
                        )
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
