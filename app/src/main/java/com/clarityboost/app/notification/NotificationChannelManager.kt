package com.clarityboost.app.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

class NotificationChannelManager(private val context: Context) {

    fun createAllChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            // enhancement_results channel: HIGH importance, vibration on, sound on — 'Enhancement Results'
            val enhancementChannel = NotificationChannel(
                CHANNEL_ID_ENHANCEMENT_RESULTS,
                "Enhancement Results",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for completed or failed enhancements"
                enableVibration(true)
                setSound(defaultSoundUri, audioAttributes)
            }

            // credits_alerts channel: DEFAULT importance — 'Credits & Rewards'
            val creditsChannel = NotificationChannel(
                CHANNEL_ID_CREDITS_ALERTS,
                "Credits & Rewards",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Updates regarding your credits and rewards"
                setSound(defaultSoundUri, audioAttributes)
            }

            // subscription_alerts channel: HIGH importance — 'Subscription Alerts'
            val subsChannel = NotificationChannel(
                CHANNEL_ID_SUBSCRIPTION_ALERTS,
                "Subscription Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts about subscription status"
                setSound(defaultSoundUri, audioAttributes)
            }

            // promotions channel: LOW importance, no sound — 'Offers & Promotions'
            val promoChannel = NotificationChannel(
                CHANNEL_ID_PROMOTIONS,
                "Offers & Promotions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Promotional offers and deals"
                setSound(null, null)
            }

            // system_alerts channel: HIGH importance — 'System Alerts'
            val systemChannel = NotificationChannel(
                CHANNEL_ID_SYSTEM_ALERTS,
                "System Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "App updates and system maintenance"
                setSound(defaultSoundUri, audioAttributes)
            }

            notificationManager.createNotificationChannels(
                listOf(
                    enhancementChannel,
                    creditsChannel,
                    subsChannel,
                    promoChannel,
                    systemChannel
                )
            )
        }
    }

    companion object {
        const val CHANNEL_ID_ENHANCEMENT_RESULTS = "enhancement_results"
        const val CHANNEL_ID_CREDITS_ALERTS = "credits_alerts"
        const val CHANNEL_ID_SUBSCRIPTION_ALERTS = "subscription_alerts"
        const val CHANNEL_ID_PROMOTIONS = "promotions"
        const val CHANNEL_ID_SYSTEM_ALERTS = "system_alerts"
    }
}
