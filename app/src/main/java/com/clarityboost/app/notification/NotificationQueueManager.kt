package com.clarityboost.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.clarityboost.app.data.repository.NotificationPreferencesRepository
import com.clarityboost.app.domain.model.NotificationPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

data class QueuedNotification(
    val type: String,
    val title: String,
    val body: String,
    val imageUrl: String? = null,
    val jobId: String? = null,
    val deepLink: String? = null,
    val creditsRemaining: Int = 0,
    val daysLeft: Int = 0,
    val errorMessage: String? = null
)

@Singleton
class NotificationQueueManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationBuilder: NotificationBuilder
) {
    private val prefs: SharedPreferences = context.getSharedPreferences("notif_queue", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun queueNotification(notification: QueuedNotification, quietHoursEndMillis: Long) {
        val list = getQueuedNotifications().toMutableList()
        list.add(notification)
        prefs.edit().putString("queue", gson.toJson(list)).apply()

        scheduleDelivery(quietHoursEndMillis)
    }

    private fun getQueuedNotifications(): List<QueuedNotification> {
        val json = prefs.getString("queue", null) ?: return emptyList()
        val type = object : TypeToken<List<QueuedNotification>>() {}.type
        return gson.fromJson(json, type) ?: emptyList()
    }

    fun deliverAll() {
        val list = getQueuedNotifications()
        prefs.edit().remove("queue").apply()

        list.forEach { item ->
            when (item.type) {
                "enhancement_complete" -> notificationBuilder.buildEnhancementCompleteNotification(item.jobId!!, item.imageUrl!!)
                "enhancement_failed" -> notificationBuilder.buildEnhancementFailedNotification(item.jobId!!, item.errorMessage)
                "credits_low" -> notificationBuilder.buildCreditsLowNotification(item.creditsRemaining)
                "credits_reset" -> notificationBuilder.buildCreditsResetNotification()
                "subscription_expiring" -> notificationBuilder.buildSubscriptionExpiringNotification(item.daysLeft)
                "promo" -> notificationBuilder.buildPromoNotification(item.title, item.body, item.imageUrl, item.deepLink)
                "system" -> notificationBuilder.buildSystemAlertNotification(item.title, item.body)
            }
        }
    }

    private fun scheduleDelivery(timeMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, QuietHoursReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context, 
            0, 
            intent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeMillis, pendingIntent)
    }
}

@AndroidEntryPoint
class QuietHoursReceiver : BroadcastReceiver() {
    @Inject
    lateinit var queueManager: NotificationQueueManager
    
    @Inject
    lateinit var repository: NotificationPreferencesRepository

    override fun onReceive(context: Context, intent: Intent) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val prefs = repository.getPreferencesSync(uid)
            if (!repository.isQuietHoursActive(prefs)) {
                queueManager.deliverAll()
            }
        }
    }
}
