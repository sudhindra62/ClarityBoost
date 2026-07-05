package com.clarityboost.app.presentation.strategy

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

object PricingOptimizer {
    
    // A/B Test Variants setup via Firebase Remote Config
    // Test INR 99/month vs INR 149/month vs INR 199/month
    // Test yearly INR 799 vs INR 999 vs INR 1199

    fun fetchSubscriptionPrice(remoteConfig: FirebaseRemoteConfig, defaultMonthly: Double, defaultYearly: Double, onConfigFetched: (monthly: Double, yearly: Double) -> Unit) {
        val configSettings = remoteConfigSettings {
            minimumFetchIntervalInSeconds = 3600
        }
        remoteConfig.setConfigSettingsAsync(configSettings)
        remoteConfig.setDefaultsAsync(mapOf(
            "subscription_monthly_inr" to defaultMonthly,
            "subscription_yearly_inr" to defaultYearly
        ))

        remoteConfig.fetchAndActivate().addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val monthly = remoteConfig.getDouble("subscription_monthly_inr")
                val yearly = remoteConfig.getDouble("subscription_yearly_inr")
                onConfigFetched(monthly, yearly)
                // Track conversion rates for each price point in Firebase Analytics based on this value
            } else {
                onConfigFetched(defaultMonthly, defaultYearly)
            }
        }
    }
}
