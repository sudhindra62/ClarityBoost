package com.clarityboost.app.analytics

import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BusinessMetricsLogger @Inject constructor(
    private val firebaseAnalytics: FirebaseAnalytics,
    private val userRepository: UserRepository
) {
    suspend fun logDailyMetrics(userId: String) {
        val user = userRepository.getUserProfile(userId).firstOrNull() ?: return
        
        // Compute LTV segment
        val ltvSegment = when {
            user.totalEnhancements == 0 -> "low"
            user.totalEnhancements <= 20 -> "medium"
            else -> "high"
        }
        
        // Compute Monetization status
        val monetizationStatus = when {
            user.subscriptionType == "premium" || user.subscriptionType == "yearly" || user.subscriptionType == "monthly" -> "subscriber"
            else -> "never_paid"
        }
        
        val engagementLevel = when {
            user.totalEnhancements == 0 -> "dormant"
            user.totalEnhancements <= 5 -> "casual"
            user.totalEnhancements <= 20 -> "active"
            else -> "power_user"
        }

        firebaseAnalytics.setUserProperty("user_ltv_segment", ltvSegment)
        firebaseAnalytics.setUserProperty("monetization_status", monetizationStatus)
        firebaseAnalytics.setUserProperty("engagement_level", engagementLevel)
        
        // Log a daily check-in event
        firebaseAnalytics.logEvent("daily_metrics_computed", null)
    }
}
