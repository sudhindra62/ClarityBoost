sed -i 's/fun buildEnhancementCompleteNotification(jobId: String, enhancedImageUrl: String) {/fun buildEnhancementCompleteNotification(jobId: String, param1: String?, param2: String?) {/g' /app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt

cat << 'INNER_EOF' >> /app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt

    fun buildUploadProgressNotification(progress: Float, text: String): android.app.Notification {
        return androidx.core.app.NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_PROGRESS)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentTitle(text)
            .setProgress(100, (progress * 100).toInt(), false)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
INNER_EOF

sed -i 's/class NotificationBuilder.*/class NotificationBuilder @javax.inject.Inject constructor(\n    private val context: android.content.Context\n) {/g' /app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt
