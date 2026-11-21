package com.clarityboost.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

data class Referral(
    @DocumentId val referralId: String = "",
    val referrerId: String = "",
    val referredUserId: String = "",
    val createdAt: Timestamp = Timestamp.now(),
    val bonusAwarded: Boolean = false
)
