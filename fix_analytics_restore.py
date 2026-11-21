import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    content = f.read()

missing_part = """    object CrashRecoveryShown : AnalyticsEvent()
    open class RewardedAdStarted(val type: String = "unknown") : AnalyticsEvent() {
        companion object : RewardedAdStarted("unknown")
    }
    open class RewardedAdSkipped(val type: String = "unknown", val watchedPercent: Int = 0) : AnalyticsEvent() {
        companion object : RewardedAdSkipped("unknown", 0)
    }
    open class RewardedAdShown(val type: String = "unknown") : AnalyticsEvent() {
        companion object : RewardedAdShown("unknown")
    }
    open class RewardedAdCompleted(val type: String = "unknown", val creditsEarned: Int = 0) : AnalyticsEvent() {
        companion object : RewardedAdCompleted("unknown", 0)
    }
    data class NotificationReceived(val type: String = "unknown") : AnalyticsEvent()
    data class NotificationTapped(val type: String, val deepLink: String) : AnalyticsEvent()
    data class StreakMilestoneReached(val days: Int, val creditsEarned: Int) : AnalyticsEvent()
    object ReferralCodeShared : AnalyticsEvent()
    data class ReferralCodeApplied(val success: Boolean) : AnalyticsEvent()
    object RatingPromptShown : AnalyticsEvent()
    object RatingPromptAccepted : AnalyticsEvent()
    object RatingPromptDismissed : AnalyticsEvent()
    data class AppUpdatePromptShown(val type: String) : AnalyticsEvent()
    object AppUpdateAccepted : AnalyticsEvent()
    data class Error(val errorType: String, val errorMessage: String) : AnalyticsEvent()
    data class LocalEnhancementStarted(val type: String, val fileType: String, val sceneProfile: String) : AnalyticsEvent()
    data class LocalEnhancementCompleted(val type: String, val durationMs: Long, val engineUsed: String) : AnalyticsEvent()
    data class LocalEnhancementFailed(val type: String, val error: String) : AnalyticsEvent()
    data class SceneAnalysisResultEvent(val isPortrait: Boolean, val isLowLight: Boolean, val isSoft: Boolean, val noiseLevel: Float) : AnalyticsEvent()
    data class TfliteGpuFallback(val reason: String) : AnalyticsEvent()
    data class FfmpegEncoderFallback(val from: String, val to: String) : AnalyticsEvent()

    data class DeviceTierSelected("""

content = content.replace("    data class DeviceTierSelected(", missing_part)

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
    f.write(content)
