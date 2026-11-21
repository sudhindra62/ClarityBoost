package com.clarityboost.app.data.model

import com.google.firebase.firestore.DocumentId

data class AppConfig(
    @DocumentId val configId: String = "",
    val freeUserDailyCredits: Int = 0,
    val premiumUserDailyCredits: Int = 0,
    val maxFileSizeMbFree: Int = 0,
    val maxFileSizeMbPremium: Int = 0,
    val maxVideoLengthSecFree: Int = 0,
    val maxVideoLengthSecPremium: Int = 0,
    val maintenanceMode: Boolean = false,
    val minimumAppVersion: String = ""
)
