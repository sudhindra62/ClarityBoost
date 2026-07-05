package com.clarityboost.app.domain.model

data class NotificationPreferences(
    val notifEnhancementComplete: Boolean = true,
    val notifEnhancementFailed: Boolean = true,
    val notifCreditsLow: Boolean = true,
    val notifCreditsReset: Boolean = false,
    val notifSubscriptionAlerts: Boolean = true,
    val notifPromotions: Boolean = false,
    val notifQuietHoursEnabled: Boolean = false,
    val notifQuietHoursStart: Int = 22,
    val notifQuietHoursEnd: Int = 8
)
