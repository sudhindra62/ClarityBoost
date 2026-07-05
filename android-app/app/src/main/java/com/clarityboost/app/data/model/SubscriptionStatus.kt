package com.clarityboost.app.data.model

import java.util.Date

sealed class SubscriptionStatus {
    data class Free(val dailyCreditsRemaining: Int, val bonusCredits: Int) : SubscriptionStatus()
    data class Premium(val plan: PremiumPlan, val expiryDate: Date, val autoRenewing: Boolean) : SubscriptionStatus()
    data class PremiumExpired(val expiredOn: Date) : SubscriptionStatus()
    object PendingPayment : SubscriptionStatus()
}

enum class PremiumPlan {
    MONTHLY,
    YEARLY,
    UNKNOWN
}
