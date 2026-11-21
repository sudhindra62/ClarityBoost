package com.clarityboost.app.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.bumptech.glide.Glide
import com.clarityboost.app.R
import com.clarityboost.app.data.repository.NotificationPreferencesRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class NotificationBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: NotificationPreferencesRepository,
    private val queueManagerProvider: Provider<NotificationQueueManager>
) {

    private fun handleQuietHours(
        builderParams: QueuedNotification,
        notificationId: Int,
        builder: NotificationCompat.Builder,
        bypassQuietHours: Boolean = false
    ) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null || bypassQuietHours) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(notificationId, builder.build())
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = repository.getPreferencesSync(uid)
                if (repository.isQuietHoursActive(prefs)) {
                    val calendar = Calendar.getInstance()
                    calendar.set(Calendar.HOUR_OF_DAY, prefs.notifQuietHoursEnd)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    if (calendar.timeInMillis <= System.currentTimeMillis()) {
                        calendar.add(Calendar.DAY_OF_YEAR, 1) // Next day
                    }
                    queueManagerProvider.get().queueNotification(builderParams, calendar.timeInMillis)
                } else {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.notify(notificationId, builder.build())
                }
            } catch (e: Exception) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(notificationId, builder.build())
            }
        }
    }

    fun buildEnhancementCompleteNotification(jobId: String, enhancedImageUrl: String? = null, ignored: String? = null) {
        var bitmap: Bitmap? = null
        try {
            bitmap = Glide.with(context)
                .asBitmap()
                .load(enhancedImageUrl)
                .submit()
                .get()
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("aienhancer://result/$jobId")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val viewPendingIntent = PendingIntent.getActivity(
            context,
            jobId.hashCode(),
            viewIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val downloadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DOWNLOAD
            putExtra(NotificationActionReceiver.EXTRA_URL, enhancedImageUrl)
            putExtra(NotificationActionReceiver.EXTRA_JOB_ID, jobId)
        }
        val downloadPendingIntent = PendingIntent.getBroadcast(
            context,
            jobId.hashCode() + 1,
            downloadIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = androidx.core.app.NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS)
            .setSmallIcon(android.R.drawable.ic_menu_gallery)
            .setContentTitle("Your photo is ready!")
            .setContentText("Tap to view your enhanced photo")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_view, "View", viewPendingIntent)
            .addAction(android.R.drawable.stat_sys_download, "Download", downloadPendingIntent)
            .setContentIntent(viewPendingIntent)

        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(bitmap).bigLargeIcon(null as Bitmap?))
        }

        val params = QueuedNotification(
            type = "enhancement_complete",
            title = "Your photo is ready!",
            body = "Tap to view your enhanced photo",
            imageUrl = enhancedImageUrl,
            jobId = jobId
        )
        handleQuietHours(params, jobId.hashCode(), builder, bypassQuietHours = true)
    }

    fun buildEnhancementFailedNotification(jobId: String, errorMessage: String?) {
        val message = errorMessage ?: "Something went wrong. Your credit has been refunded."
        val retryIntent = Intent(Intent.ACTION_VIEW, Uri.parse("aienhancer://enhance")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val retryPendingIntent = PendingIntent.getActivity(
            context,
            jobId.hashCode(),
            retryIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = androidx.core.app.NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Enhancement failed")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_revert, "Try Again", retryPendingIntent)
            .setContentIntent(retryPendingIntent)

        val params = QueuedNotification(
            type = "enhancement_failed",
            title = "Enhancement failed",
            body = message,
            jobId = jobId,
            errorMessage = errorMessage
        )
        handleQuietHours(params, jobId.hashCode(), builder)
    }

    fun buildCreditsLowNotification(creditsRemaining: Int) {
        val creditsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("aienhancer://credits")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val creditsPendingIntent = PendingIntent.getActivity(
            context,
            0,
            creditsIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val premiumIntent = Intent(Intent.ACTION_VIEW, Uri.parse("aienhancer://subscription")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val premiumPendingIntent = PendingIntent.getActivity(
            context,
            1,
            premiumIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_CREDITS_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Only $creditsRemaining credit left today")
            .setContentText("Watch an ad for +2 bonus credits or upgrade to Premium")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .addAction(android.R.drawable.btn_star_big_on, "Get Credits", creditsPendingIntent)
            .addAction(android.R.drawable.btn_star_big_on, "Go Premium", premiumPendingIntent)
            .setContentIntent(creditsPendingIntent)

        val params = QueuedNotification(
            type = "credits_low",
            title = "Only $creditsRemaining credit left today",
            body = "Watch an ad for +2 bonus credits or upgrade to Premium",
            creditsRemaining = creditsRemaining
        )
        handleQuietHours(params, "credits_low".hashCode(), builder)
    }

    fun buildCreditsResetNotification() {
        val calendar = Calendar.getInstance()
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        if (hour in 8..10) {
            val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_CREDITS_ALERTS)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Your free credits are back!")
                .setContentText("5 free enhancements ready for you today")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
            
            val params = QueuedNotification(
                type = "credits_reset",
                title = "Your free credits are back!",
                body = "5 free enhancements ready for you today"
            )
            handleQuietHours(params, "credits_reset".hashCode(), builder)
        }
    }

    fun buildSubscriptionExpiringNotification(daysLeft: Int) {
        val renewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("aienhancer://subscription")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val renewPendingIntent = PendingIntent.getActivity(
            context,
            0,
            renewIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_SUBSCRIPTION_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Premium expires in $daysLeft days")
            .setContentText("Renew now to keep unlimited enhancements")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(android.R.drawable.btn_star_big_on, "Renew", renewPendingIntent)
            .setContentIntent(renewPendingIntent)

        val params = QueuedNotification(
            type = "subscription_expiring",
            title = "Premium expires in $daysLeft days",
            body = "Renew now to keep unlimited enhancements",
            daysLeft = daysLeft
        )
        handleQuietHours(params, "subs_expiring".hashCode(), builder)
    }

    fun buildPromoNotification(title: String, body: String, imageUrl: String?, deepLink: String?) {
        var bitmap: Bitmap? = null
        if (!imageUrl.isNullOrEmpty()) {
            try {
                bitmap = Glide.with(context)
                    .asBitmap()
                    .load(imageUrl)
                    .submit()
                    .get()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_PROMOTIONS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)

        if (bitmap != null) {
            builder.setLargeIcon(bitmap)
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(bitmap).bigLargeIcon(null as Bitmap?))
        }

        if (!deepLink.isNullOrEmpty()) {
            val linkIntent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val linkPendingIntent = PendingIntent.getActivity(
                context,
                deepLink.hashCode(),
                linkIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.setContentIntent(linkPendingIntent)
        }

        val params = QueuedNotification(
            type = "promo",
            title = title,
            body = body,
            imageUrl = imageUrl,
            deepLink = deepLink
        )
        handleQuietHours(params, title.hashCode(), builder)
    }

    fun buildSystemAlertNotification(title: String, body: String) {
        val intent = Intent(context, com.clarityboost.app.presentation.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_SYSTEM_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        val params = QueuedNotification(
            type = "system",
            title = title,
            body = body
        )
        handleQuietHours(params, title.hashCode(), builder)
    }

    fun buildUploadProgressNotification(progress: Float, text: String): android.app.Notification {
        return androidx.core.app.NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentTitle(text)
            .setProgress(100, (progress * 100).toInt(), false)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
