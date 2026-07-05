package com.clarityboost.app.remoteconfig

import com.google.firebase.remoteconfig.FirebaseRemoteConfig

data class RemoteConfig(
    val freeUserDailyCredits: Int,
    val premiumMonthlyPriceInr: Long,
    val premiumYearlyPriceInr: Long,
    val maxFileSizeMbFree: Long,
    val maxFileSizeMbPremium: Long,
    val rewardedAdCooldownMinutes: Long,
    val enableVideoEnhancement: Boolean,
    val enableColorizeFeature: Boolean,
    val showReferralFeature: Boolean,
    val onboardingVariant: String,
    val subscriptionScreenVariant: String,
    val homeCtaText: String,
    val maintenanceMessage: String
) {
    companion object {
        fun fromFirebase(config: FirebaseRemoteConfig): RemoteConfig {
            return RemoteConfig(
                freeUserDailyCredits = config.getLong("free_user_daily_credits").toInt(),
                premiumMonthlyPriceInr = config.getLong("premium_monthly_price_inr"),
                premiumYearlyPriceInr = config.getLong("premium_yearly_price_inr"),
                maxFileSizeMbFree = config.getLong("max_file_size_mb_free"),
                maxFileSizeMbPremium = config.getLong("max_file_size_mb_premium"),
                rewardedAdCooldownMinutes = config.getLong("rewarded_ad_cooldown_minutes"),
                enableVideoEnhancement = config.getBoolean("enable_video_enhancement"),
                enableColorizeFeature = config.getBoolean("enable_colorize_feature"),
                showReferralFeature = config.getBoolean("show_referral_feature"),
                onboardingVariant = config.getString("onboarding_variant"),
                subscriptionScreenVariant = config.getString("subscription_screen_variant"),
                homeCtaText = config.getString("home_cta_text"),
                maintenanceMessage = config.getString("maintenance_message")
            )
        }
    }
}
