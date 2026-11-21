package com.clarityboost.app.ads

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdAvailabilityMonitor @Inject constructor(
    private val adMonetizationManager: AdMonetizationManager
) {
    private val _isRewardedAdReady = MutableStateFlow(false)
    val isRewardedAdReady: StateFlow<Boolean> = _isRewardedAdReady.asStateFlow()

    init {
        CoroutineScope(Dispatchers.Default).launch {
            while(true) {
                updateAdReadyStatus()
                delay(1000)
            }
        }
    }

    fun preloadNow() {
        adMonetizationManager.initialize()
        adMonetizationManager.loadAllAds()
        updateAdReadyStatus()
    }

    fun updateAdReadyStatus() {
        // Assume checking either IMAGE or VIDEO rewarded ad
        val isReady = adMonetizationManager.isAdReady(AdType.REWARDED_IMAGE) || 
                      adMonetizationManager.isAdReady(AdType.REWARDED_VIDEO)
        _isRewardedAdReady.value = isReady
    }
}
