package com.clarityboost.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class UserModel(
    @DocumentId val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val createdAt: Timestamp = Timestamp.now(),
    val subscriptionType: String = "free",
    val subscriptionPlan: String? = null,
    val subscriptionExpiryDate: Timestamp? = null,
    val subscriptionAutoRenewing: Boolean = false,
    val purchaseToken: String? = null,
    val totalCreditsPurchased: Int = 0,
    val dailyCredits: Int = 5,
    val totalEnhancements: Int = 0,
    val lastCreditReset: Timestamp = Timestamp.now(),
    val fcmToken: String? = null,
    val isActive: Boolean = true,
    
    // Phase 2 Fields
    val storageUsedBytes: Long = 0L,
    val preferredEnhancementType: String = "upscale",
    val notificationsEnabled: Boolean = true,
    val appLanguage: String = "en",
    val referralCode: String = "",
    val referredBy: String? = null,
    val bonusCredits: Int = 0,
    val adRewardedCredits: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val lastStreakDate: Timestamp? = null,
    
    // Phase 6 Fields
    val watermarkRemoved: Boolean = false,
    val noAdsBoostExpiry: Timestamp? = null,
    val priorityBoostExpiry: Timestamp? = null
)
