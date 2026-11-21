cat /app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt | \
sed 's/class NotificationBuilder @javax.inject.Inject constructor(\n    private val context: android.content.Context\n) {/class NotificationBuilder @Inject constructor(/g' > temp.kt
mv temp.kt /app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt
