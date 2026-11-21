import sys
import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt', 'r') as f:
    content = f.read()

content = content.replace('fun buildEnhancementCompleteNotification(jobId: String, param1: String?, param2: String?) {', 'fun buildEnhancementCompleteNotification(jobId: String, enhancedImageUrl: String?, ignored: String?) {')

content = content.replace('CHANNEL_ID_ENHANCEMENT_PROGRESS', 'CHANNEL_ID_ENHANCEMENT_RESULTS')
content = content.replace('val builder = NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS)', 'val builder = androidx.core.app.NotificationCompat.Builder(context, NotificationChannelManager.CHANNEL_ID_ENHANCEMENT_RESULTS)')

# Fix the MatchGroup / enhancedImageUrl issue. 
# There might have been some other regex match that got incorrectly updated.
# Let's fix the submit() error, perhaps Glide was modified?

with open('/app/applet/app/src/main/java/com/clarityboost/app/notification/NotificationBuilder.kt', 'w') as f:
    f.write(content)

