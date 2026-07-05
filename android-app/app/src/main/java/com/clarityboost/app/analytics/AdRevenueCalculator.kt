package com.clarityboost.app.analytics

import javax.inject.Inject
import javax.inject.Singleton

data class RevenueEstimate(
    val totalRevenueInr: Float,
    val rewardedRevenueInr: Float,
    val bannerRevenueInr: Float,
    val nativeRevenueInr: Float,
    val appOpenRevenueInr: Float
)

@Singleton
class AdRevenueCalculator @Inject constructor() {
    var dailyActiveUsers: Int = 10000
    var freeUserPercent: Float = 0.85f
    var rewardedAdCompletionRate: Float = 0.65f
    var bannerEcpmInr: Float = 30.0f
    var rewardedEcpmInr: Float = 150.0f
    var nativeEcpmInr: Float = 80.0f
    var appOpenEcpmInr: Float = 60.0f

    fun estimateMonthlyRevenueInr(): RevenueEstimate {
        val daysInMonth = 30f
        val freeUsers = dailyActiveUsers * freeUserPercent

        // Assumptions per user per day:
        // App open: 1.5 times
        // Resumes with native: 3 times
        // Banner impressions: 10 times
        // Rewarded starts: 2 times
        
        val dailyAppOpenImpressions = freeUsers * 1.5f
        val dailyNativeImpressions = freeUsers * 3.0f
        val dailyBannerImpressions = freeUsers * 10.0f
        
        val dailyRewardedStarts = freeUsers * 2.0f
        val dailyRewardedCompletions = dailyRewardedStarts * rewardedAdCompletionRate

        val monthlyAppOpen = (dailyAppOpenImpressions / 1000f) * appOpenEcpmInr * daysInMonth
        val monthlyNative = (dailyNativeImpressions / 1000f) * nativeEcpmInr * daysInMonth
        val monthlyBanner = (dailyBannerImpressions / 1000f) * bannerEcpmInr * daysInMonth
        val monthlyRewarded = (dailyRewardedCompletions / 1000f) * rewardedEcpmInr * daysInMonth

        val total = monthlyAppOpen + monthlyNative + monthlyBanner + monthlyRewarded

        return RevenueEstimate(
            totalRevenueInr = total,
            rewardedRevenueInr = monthlyRewarded,
            bannerRevenueInr = monthlyBanner,
            nativeRevenueInr = monthlyNative,
            appOpenRevenueInr = monthlyAppOpen
        )
    }
}
