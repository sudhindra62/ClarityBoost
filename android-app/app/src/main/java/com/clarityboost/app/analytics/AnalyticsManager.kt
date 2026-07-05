package com.clarityboost.app.analytics

import android.os.Bundle
import android.util.Log
import com.clarityboost.app.BuildConfig
import com.clarityboost.app.data.model.UserModel
import com.google.firebase.analytics.FirebaseAnalytics
import javax.inject.Inject
import javax.inject.Singleton

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class AnalyticsManager @Inject constructor(
    private val firebaseAnalytics: FirebaseAnalytics
) {
    private val TAG = "Analytics"

    private val _debugEvents = MutableStateFlow<List<Pair<String, Map<String, Any>>>>(emptyList())
    val debugEvents: StateFlow<List<Pair<String, Map<String, Any>>>> = _debugEvents.asStateFlow()

    fun logEvent(event: AnalyticsEvent) {
        try {
            val (eventName, params) = mapEvent(event)
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "logEvent: $eventName, params: $params")
                
                // Store event for Debug UI
                val list = _debugEvents.value.toMutableList()
                val paramMap = mutableMapOf<String, Any>()
                params?.keySet()?.forEach { key -> 
                    @Suppress("DEPRECATION")
                    val value = params.get(key)
                    if (value != null) {
                        paramMap[key] = value
                    }
                }
                list.add(0, Pair(eventName, paramMap))
                if (list.size > 100) list.removeLast()
                _debugEvents.value = list
            }
            firebaseAnalytics.logEvent(eventName, params)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to log event: $event", e)
            }
        }
    }

    private val _debugProperties = MutableStateFlow<Map<String, String>>(emptyMap())
    val debugProperties: StateFlow<Map<String, String>> = _debugProperties.asStateFlow()

    fun setUserProperty(key: String, value: String) {
        try {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "setUserProperty: $key = $value")
                val props = _debugProperties.value.toMutableMap()
                props[key] = value
                _debugProperties.value = props
            }
            firebaseAnalytics.setUserProperty(key, value)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to set user property: $key = $value", e)
            }
        }
    }

    fun setAnalyticsCollectionEnabled(enabled: Boolean) {
        firebaseAnalytics.setAnalyticsCollectionEnabled(enabled)
    }

    fun clearDebugData() {
        if (BuildConfig.DEBUG) {
            _debugEvents.value = emptyList()
            _debugProperties.value = emptyMap()
            firebaseAnalytics.resetAnalyticsData()
        }
    }

    fun setUserId(userId: String) {
        try {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "setUserId: $userId")
            }
            firebaseAnalytics.setUserId(userId)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to set user id: $userId", e)
            }
        }
    }

    fun clearUserId() {
        try {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "clearUserId")
            }
            firebaseAnalytics.setUserId(null)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to clear user id", e)
            }
        }
    }

    fun setUserProperties(userModel: UserModel) {
        try {
            // Subscription Type
            val subscriptionType = if (userModel.isActive && userModel.subscriptionType != "free") "premium" else "free"
            setUserProperty("subscription_type", subscriptionType)

            // Total Enhancements Bucketed
            val enhancementsBucket = when (userModel.totalEnhancements) {
                0 -> "0"
                in 1..5 -> "1-5"
                in 6..20 -> "6-20"
                in 21..50 -> "21-50"
                else -> "50+"
            }
            setUserProperty("total_enhancements", enhancementsBucket)

            // App Language
            setUserProperty("app_language", userModel.appLanguage)

            // Has Used Referral
            val hasUsedReferral = (userModel.referredBy != null).toString()
            setUserProperty("has_used_referral", hasUsedReferral)

            // Days Since Install Bucketed
            val daysSinceInstall = ((System.currentTimeMillis() - userModel.createdAt.toDate().time) / (1000 * 60 * 60 * 24)).toInt()
            val daysBucket = when {
                daysSinceInstall <= 1 -> "0-1"
                daysSinceInstall in 2..7 -> "2-7"
                daysSinceInstall in 8..30 -> "8-30"
                else -> "30+"
            }
            setUserProperty("days_since_install", daysBucket)

        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Failed to set user properties", e)
            }
        }
    }

    private fun mapEvent(event: AnalyticsEvent): Pair<String, Bundle?> {
        val bundle = Bundle()
        val eventName = when (event) {
            is AnalyticsEvent.AppOpen -> {
                bundle.putString("source", event.source)
                "app_open"
            }
            is AnalyticsEvent.ScreenView -> {
                bundle.putString(FirebaseAnalytics.Param.SCREEN_NAME, event.screenName)
                bundle.putString(FirebaseAnalytics.Param.SCREEN_CLASS, event.screenClass)
                FirebaseAnalytics.Event.SCREEN_VIEW
            }
            is AnalyticsEvent.SignUp -> {
                bundle.putString(FirebaseAnalytics.Param.METHOD, event.method)
                FirebaseAnalytics.Event.SIGN_UP
            }
            is AnalyticsEvent.Login -> {
                bundle.putString(FirebaseAnalytics.Param.METHOD, event.method)
                FirebaseAnalytics.Event.LOGIN
            }
            is AnalyticsEvent.Logout -> {
                "logout"
            }
            is AnalyticsEvent.OnboardingStarted -> {
                "onboarding_started"
            }
            is AnalyticsEvent.OnboardingCompleted -> {
                "onboarding_completed"
            }
            is AnalyticsEvent.OnboardingSkipped -> {
                bundle.putInt("page_skipped_on", event.pageSkippedOn)
                "onboarding_skipped"
            }
            is AnalyticsEvent.EnhancementStarted -> {
                bundle.putString("type", event.type)
                bundle.putString("file_type", event.fileType)
                bundle.putFloat("file_size_mb", event.fileSizeMb)
                bundle.putBoolean("is_premium", event.isPremium)
                "enhancement_started"
            }
            is AnalyticsEvent.EnhancementCompleted -> {
                bundle.putString("type", event.type)
                bundle.putString("file_type", event.fileType)
                bundle.putLong("processing_time_ms", event.processingTimeMs)
                bundle.putBoolean("is_premium", event.isPremium)
                "enhancement_completed"
            }
            is AnalyticsEvent.EnhancementFailed -> {
                bundle.putString("type", event.type)
                bundle.putString("error_code", event.errorCode)
                "enhancement_failed"
            }
            is AnalyticsEvent.EnhancementCancelled -> {
                bundle.putString("type", event.type)
                bundle.putString("cancelled_at_stage", event.cancelledAtStage)
                "enhancement_cancelled"
            }
            is AnalyticsEvent.FileSelected -> {
                bundle.putString("file_type", event.fileType)
                bundle.putFloat("file_size_mb", event.fileSizeMb)
                bundle.putString("source", event.source)
                "file_selected"
            }
            is AnalyticsEvent.QualitySelected -> {
                bundle.putString("quality", event.quality)
                "quality_selected"
            }
            is AnalyticsEvent.ResultDownloaded -> {
                bundle.putString("file_type", event.fileType)
                "result_downloaded"
            }
            is AnalyticsEvent.ResultShared -> {
                bundle.putString("platform", event.platform)
                FirebaseAnalytics.Event.SHARE
            }
            is AnalyticsEvent.BeforeAfterSliderUsed -> {
                "before_after_slider_used"
            }
            is AnalyticsEvent.ResultFavorited -> {
                "result_favorited"
            }
            is AnalyticsEvent.ResultDeleted -> {
                "result_deleted"
            }
            is AnalyticsEvent.RetryEnhancement -> {
                "retry_enhancement"
            }
            is AnalyticsEvent.SubscriptionScreenViewed -> {
                bundle.putString("source", event.source)
                "subscription_screen_viewed"
            }
            is AnalyticsEvent.SubscriptionPlanSelected -> {
                bundle.putString("plan", event.plan)
                "subscription_plan_selected"
            }
            is AnalyticsEvent.SubscriptionPurchaseStarted -> {
                bundle.putString("plan", event.plan)
                "subscription_purchase_started"
            }
            is AnalyticsEvent.SubscriptionPurchaseCompleted -> {
                bundle.putString("plan", event.plan)
                bundle.putDouble(FirebaseAnalytics.Param.VALUE, event.revenueUsd)
                bundle.putString(FirebaseAnalytics.Param.CURRENCY, "USD")
                FirebaseAnalytics.Event.PURCHASE
            }
            is AnalyticsEvent.SubscriptionPurchaseFailed -> {
                bundle.putString("plan", event.plan)
                bundle.putString("error_code", event.errorCode)
                "subscription_purchase_failed"
            }
            is AnalyticsEvent.SubscriptionRestored -> {
                "subscription_restored"
            }
            is AnalyticsEvent.CreditPackViewed -> {
                "credit_pack_viewed"
            }
            is AnalyticsEvent.CreditPackPurchased -> {
                bundle.putInt("pack_size", event.packSize)
                bundle.putDouble(FirebaseAnalytics.Param.VALUE, event.revenueUsd)
                bundle.putString(FirebaseAnalytics.Param.CURRENCY, "USD")
                "credit_pack_purchased"
            }
            is AnalyticsEvent.OutOfCreditsDialogShown -> {
                "out_of_credits_dialog_shown"
            }
            is AnalyticsEvent.NativeAdShown -> {
                bundle.putString("screen", event.screen)
                "native_ad_shown"
            }
            is AnalyticsEvent.NativeAdDismissed -> {
                bundle.putString("screen", event.screen)
                bundle.putInt("time_visible_seconds", event.timeVisibleSeconds)
                "native_ad_dismissed"
            }
            is AnalyticsEvent.NativeAdClicked -> {
                bundle.putString("screen", event.screen)
                "native_ad_clicked"
            }
            is AnalyticsEvent.AppOpenAdShown -> {
                "app_open_ad_shown"
            }
            is AnalyticsEvent.AppOpenAdDismissed -> {
                bundle.putInt("watched_seconds", event.watchedSeconds)
                "app_open_ad_dismissed"
            }
            is AnalyticsEvent.InterstitialPromptShown -> {
                bundle.putInt("enhancement_count", event.enhancementCount)
                "interstitial_prompt_shown"
            }
            is AnalyticsEvent.InterstitialPromptAccepted -> {
                "interstitial_prompt_accepted"
            }
            is AnalyticsEvent.InterstitialPromptDismissed -> {
                "interstitial_prompt_dismissed"
            }
            is AnalyticsEvent.RewardedAdShown -> {
                bundle.putString("type", event.type)
                "rewarded_ad_shown"
            }
            is AnalyticsEvent.RewardedAdCompleted -> {
                bundle.putString("type", event.type)
                bundle.putInt("credits_earned", event.creditsEarned)
                FirebaseAnalytics.Event.EARN_VIRTUAL_CURRENCY
            }
            is AnalyticsEvent.RewardedAdSkipped -> {
                bundle.putString("type", event.type)
                bundle.putInt("watched_percent", event.watchedPercent)
                "rewarded_ad_skipped"
            }
            is AnalyticsEvent.AdRevenueEarned -> {
                bundle.putString("ad_type", event.adType)
                bundle.putLong("value_micros", event.valueMicros)
                bundle.putString("network", event.network)
                "ad_revenue_earned"
            }
            is AnalyticsEvent.WatermarkRemovalPurchased -> {
                "watermark_removal_purchased"
            }
            is AnalyticsEvent.BoostPackViewed -> {
                bundle.putString("pack_type", event.packType)
                "boost_pack_viewed"
            }
            is AnalyticsEvent.BoostPackPurchased -> {
                bundle.putString("pack_type", event.packType)
                bundle.putInt("price_inr", event.priceInr)
                "boost_pack_purchased"
            }
            is AnalyticsEvent.SeasonalOfferViewed -> {
                bundle.putString("offer_name", event.offerName)
                "seasonal_offer_viewed"
            }
            is AnalyticsEvent.SeasonalOfferPurchased -> {
                bundle.putString("offer_name", event.offerName)
                bundle.putInt("discount_percent", event.discountPercent)
                "seasonal_offer_purchased"
            }
            is AnalyticsEvent.GiftCreditsSent -> {
                bundle.putInt("credit_amount", event.creditAmount)
                "gift_credits_sent"
            }
            is AnalyticsEvent.GiftCreditsReceived -> {
                bundle.putInt("credit_amount", event.creditAmount)
                "gift_credits_received"
            }
            is AnalyticsEvent.NotificationReceived -> {
                bundle.putString("type", event.type)
                "notification_received"
            }
            is AnalyticsEvent.NotificationTapped -> {
                bundle.putString("type", event.type)
                bundle.putString("deep_link", event.deepLink)
                "notification_tapped"
            }
            is AnalyticsEvent.StreakMilestoneReached -> {
                bundle.putInt("days", event.days)
                bundle.putInt("credits_earned", event.creditsEarned)
                "streak_milestone_reached"
            }
            is AnalyticsEvent.ReferralCodeShared -> {
                "referral_code_shared"
            }
            is AnalyticsEvent.ReferralCodeApplied -> {
                bundle.putBoolean("success", event.success)
                "referral_code_applied"
            }
            is AnalyticsEvent.RatingPromptShown -> {
                "rating_prompt_shown"
            }
            is AnalyticsEvent.RatingPromptAccepted -> {
                "rating_prompt_accepted"
            }
            is AnalyticsEvent.RatingPromptDismissed -> {
                "rating_prompt_dismissed"
            }
            is AnalyticsEvent.AppUpdatePromptShown -> {
                bundle.putString("type", event.type)
                "app_update_prompt_shown"
            }
            is AnalyticsEvent.AppUpdateAccepted -> {
                "app_update_accepted"
            }
            is AnalyticsEvent.Error -> {
                bundle.putString("message", event.errorMessage)
                "error"
            }
            else -> {
                "unknown_event"
            }
        }
        return Pair(eventName, if (bundle.isEmpty) null else bundle)
    }
}
