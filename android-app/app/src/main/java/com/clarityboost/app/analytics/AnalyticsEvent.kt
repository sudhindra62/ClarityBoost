package com.clarityboost.app.analytics

sealed class AnalyticsEvent {
    // Authentication events
    data class AppOpen(val source: String) : AnalyticsEvent()
    data class ScreenView(val screenName: String, val screenClass: String) : AnalyticsEvent()
    data class SignUp(val method: String) : AnalyticsEvent()
    data class Login(val method: String) : AnalyticsEvent()
    object Logout : AnalyticsEvent()
    object OnboardingStarted : AnalyticsEvent()
    object OnboardingCompleted : AnalyticsEvent()
    data class OnboardingSkipped(val pageSkippedOn: Int) : AnalyticsEvent()

    // Enhancement events
    data class EnhancementStarted(val type: String, val fileType: String, val fileSizeMb: Float, val isPremium: Boolean) : AnalyticsEvent()
    data class EnhancementCompleted(val type: String, val fileType: String, val processingTimeMs: Long, val isPremium: Boolean) : AnalyticsEvent()
    data class EnhancementFailed(val type: String, val errorCode: String) : AnalyticsEvent()
    data class EnhancementCancelled(val type: String, val cancelledAtStage: String) : AnalyticsEvent()
    data class FileSelected(val fileType: String, val fileSizeMb: Float, val source: String) : AnalyticsEvent()
    data class QualitySelected(val quality: String) : AnalyticsEvent()
    data class ResultDownloaded(val fileType: String) : AnalyticsEvent()
    data class ResultShared(val platform: String) : AnalyticsEvent()
    object BeforeAfterSliderUsed : AnalyticsEvent()
    object ResultFavorited : AnalyticsEvent()
    object ResultDeleted : AnalyticsEvent()
    object RetryEnhancement : AnalyticsEvent()

    // Monetization events
    data class SubscriptionScreenViewed(val source: String) : AnalyticsEvent()
    data class SubscriptionPlanSelected(val plan: String) : AnalyticsEvent()
    data class SubscriptionPurchaseStarted(val plan: String) : AnalyticsEvent()
    data class SubscriptionPurchaseCompleted(val plan: String, val revenueUsd: Double) : AnalyticsEvent()
    data class SubscriptionPurchaseFailed(val plan: String, val errorCode: String) : AnalyticsEvent()
    object SubscriptionRestored : AnalyticsEvent()
    object CreditPackViewed : AnalyticsEvent()
    data class CreditPackPurchased(val packSize: Int, val revenueUsd: Double) : AnalyticsEvent()
    object OutOfCreditsDialogShown : AnalyticsEvent()
    
    // Ad & Boost Events (Phase 8 additions)
    data class NativeAdShown(val screen: String) : AnalyticsEvent()
    data class NativeAdDismissed(val screen: String, val timeVisibleSeconds: Int) : AnalyticsEvent()
    data class NativeAdClicked(val screen: String) : AnalyticsEvent()
    object AppOpenAdShown : AnalyticsEvent()
    data class AppOpenAdDismissed(val watchedSeconds: Int) : AnalyticsEvent()
    data class InterstitialPromptShown(val enhancementCount: Int) : AnalyticsEvent()
    object InterstitialPromptAccepted : AnalyticsEvent()
    object InterstitialPromptDismissed : AnalyticsEvent()
    data class AdRevenueEarned(val adType: String, val valueMicros: Long, val network: String) : AnalyticsEvent()
    object WatermarkRemovalPurchased : AnalyticsEvent()
    data class BoostPackViewed(val packType: String) : AnalyticsEvent()
    data class BoostPackPurchased(val packType: String, val priceInr: Int) : AnalyticsEvent()
    data class SeasonalOfferViewed(val offerName: String) : AnalyticsEvent()
    data class SeasonalOfferPurchased(val offerName: String, val discountPercent: Int) : AnalyticsEvent()
    data class GiftCreditsSent(val creditAmount: Int) : AnalyticsEvent()
    data class GiftCreditsReceived(val creditAmount: Int) : AnalyticsEvent()

    // Engagement events
    data class Custom(val eventName: String, val params: Map<String, Any> = emptyMap()) : AnalyticsEvent() {
        constructor(eventName: String, bundle: android.os.Bundle) : this(
            eventName,
            bundle.keySet().associateWith { key ->
                @Suppress("DEPRECATION")
                bundle.get(key) ?: ""
            }
        )
    }
    data class CustomEvent(val eventName: String, val params: Map<String, Any> = emptyMap()) : AnalyticsEvent() {
        constructor(eventName: String, bundle: android.os.Bundle) : this(
            eventName,
            bundle.keySet().associateWith { key ->
                @Suppress("DEPRECATION")
                bundle.get(key) ?: ""
            }
        )
    }
    object CrashRecoveryShown : AnalyticsEvent()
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
}
