package com.clarityboost.app.domain.model

data class CreditBreakdown(
    val dailyCredits: Int,
    val bonusCredits: Int,
    val adRewardedCredits: Int,
    val nextResetTime: Long
)
