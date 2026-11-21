package com.clarityboost.app.domain.model

enum class FreePassReason {
    NO_AD_FILL, AD_LOADING_TIMEOUT, OFFLINE
}

sealed class GatePermission {
    object PremiumUnlimited : GatePermission()
    data class HasDailyCredits(val remaining: Int) : GatePermission()
    data class HasAdCredits(val remaining: Int) : GatePermission()
    data class WatchAdToEnhance(val adReady: Boolean) : GatePermission()
    data class FreePass(val reason: FreePassReason) : GatePermission()
}
