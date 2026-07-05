package com.clarityboost.app.ads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdSequenceController @Inject constructor(
    private val adPrefs: AdPreferencesManager
) {
    // Limits
    private val MIN_TIME_BETWEEN_ANY_FULLSCREEN = 90 * 1000L // 90 seconds
    private val APP_OPEN_COOLDOWN = 4 * 60 * 60 * 1000L // 4 hours
    private val INTERSTITIAL_COOLDOWN = 3 * 60 * 1000L // 3 minutes

    private val _isShowingFullscreenAd = MutableStateFlow(false)
    val isShowingFullscreenAd: StateFlow<Boolean> = _isShowingFullscreenAd.asStateFlow()
    
    fun setShowingFullscreenAd(isShowing: Boolean) {
        _isShowingFullscreenAd.value = isShowing
    }

    suspend fun isAdAllowed(type: AdType): Boolean {
        if (_isShowingFullscreenAd.value) return false // Prevent concurrent fullscreen ads

        val now = System.currentTimeMillis()
        val lastAnyTime = adPrefs.getLastFullscreenAdTime()
        
        // 90 seconds limit for any fullscreen ad against another
        if (type == AdType.APP_OPEN || type == AdType.REWARDED_INTERSTITIAL) {
            if (now - lastAnyTime < MIN_TIME_BETWEEN_ANY_FULLSCREEN) return false
        }

        return when (type) {
            AdType.APP_OPEN -> {
                val lastAppOpen = adPrefs.getLastAppOpenTime()
                now - lastAppOpen >= APP_OPEN_COOLDOWN
            }
            AdType.REWARDED_INTERSTITIAL -> {
                val lastInterstitial = adPrefs.getLastInterstitialTime()
                now - lastInterstitial >= INTERSTITIAL_COOLDOWN
            }
            AdType.REWARDED_IMAGE, AdType.REWARDED_VIDEO -> true // user-initiated always allowed
            AdType.NATIVE, AdType.BANNER -> true // passive always allowed
        }
    }

    suspend fun recordAdShown(type: AdType) {
        val now = System.currentTimeMillis()
        if (type != AdType.NATIVE && type != AdType.BANNER) {
            adPrefs.setLastFullscreenAdTime(now)
        }
        when (type) {
            AdType.APP_OPEN -> adPrefs.setLastAppOpenTime(now)
            AdType.REWARDED_INTERSTITIAL -> adPrefs.setLastInterstitialTime(now)
            else -> {}
        }
    }
}
