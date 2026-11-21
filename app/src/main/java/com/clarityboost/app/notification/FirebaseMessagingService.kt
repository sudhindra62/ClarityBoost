package com.clarityboost.app.notification

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService as GoogleFirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class FirebaseMessagingService : GoogleFirebaseMessagingService() {

    @Inject
    lateinit var fcmTokenManager: FcmTokenManager

    @Inject
    lateinit var notificationBuilder: NotificationBuilder

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val userId = FirebaseAuth.getInstance().currentUser?.uid
        if (userId != null) {
            CoroutineScope(Dispatchers.IO).launch {
                fcmTokenManager.refreshAndSaveToken(userId)
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val data = remoteMessage.data
        val type = data["type"]

        val title = data["title"] ?: remoteMessage.notification?.title ?: "Clarity Boost"
        val body = data["body"] ?: remoteMessage.notification?.body ?: ""

        val inAppMessage = InAppMessage(title, body, type, data)
        FcmMessageReceiver.incomingMessages.tryEmit(inAppMessage)

        when (type) {
            "enhancement_complete" -> {
                val jobId = data["jobId"] ?: return
                val enhancedImageUrl = data["thumbnailUrl"] ?: ""
                notificationBuilder.buildEnhancementCompleteNotification(jobId, enhancedImageUrl)
            }
            "enhancement_failed" -> {
                val jobId = data["jobId"] ?: return
                val errorMessage = data["error"]
                notificationBuilder.buildEnhancementFailedNotification(jobId, errorMessage)
            }
            "credits_low" -> {
                val creditsRemaining = data["creditsRemaining"]?.toIntOrNull() ?: 1
                notificationBuilder.buildCreditsLowNotification(creditsRemaining)
            }
            "credits_reset" -> {
                notificationBuilder.buildCreditsResetNotification()
            }
            "subscription_expiring" -> {
                val daysLeft = data["daysLeft"]?.toIntOrNull() ?: 3
                notificationBuilder.buildSubscriptionExpiringNotification(daysLeft)
            }
            "subscription_expired" -> {
                notificationBuilder.buildSubscriptionExpiringNotification(0)
            }
            "promo_offer" -> {
                val imageUrl = data["imageUrl"]
                val deepLink = data["deepLink"]
                notificationBuilder.buildPromoNotification(title, body, imageUrl, deepLink)
            }
            "storage_full", "app_update", "maintenance" -> {
                notificationBuilder.buildSystemAlertNotification(title, body)
            }
            else -> {
                // system alerts etc
                notificationBuilder.buildSystemAlertNotification(title, body)
            }
        }
    }
}
