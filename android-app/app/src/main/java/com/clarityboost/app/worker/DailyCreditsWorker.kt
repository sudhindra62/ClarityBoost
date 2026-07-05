package com.clarityboost.app.worker

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.clarityboost.app.R
import com.clarityboost.app.data.repository.NotificationPreferencesRepository
import com.clarityboost.app.notification.NotificationBuilder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import java.util.Calendar

@HiltWorker
class DailyCreditsWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val repository: NotificationPreferencesRepository,
    private val notificationBuilder: NotificationBuilder,
    private val firestore: FirebaseFirestore
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success() // Return success if not logged in
        val prefs = repository.getPreferencesSync(uid)
        
        // Ensure notifCreditsReset is true based on instructions
        if (prefs.notifCreditsReset) {
            try {
                // Check if user has not already opened app that day
                val userDoc = firestore.collection("users").document(uid).get().await()
                val lastAppOpen = userDoc.getTimestamp("lastAppOpen")?.toDate()
                
                var openedToday = false
                if (lastAppOpen != null) {
                    val openCal = Calendar.getInstance().apply { time = lastAppOpen }
                    val nowCal = Calendar.getInstance()
                    
                    if (openCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
                        openCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)) {
                        openedToday = true
                    }
                }
                
                if (!openedToday) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    
                    val intent = Intent(context, com.clarityboost.app.presentation.MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    val pendingIntent = PendingIntent.getActivity(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )

                    val builder = NotificationCompat.Builder(context, "clarity_boost_alerts")
                        .setSmallIcon(android.R.drawable.sym_def_app_icon)
                        .setContentTitle("Your 5 free enhancements are ready!")
                        .setContentText("Open the app to enhance your photos.")
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)

                    notificationManager.notify("credits_reset".hashCode(), builder.build())
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        return Result.success()
    }
}
