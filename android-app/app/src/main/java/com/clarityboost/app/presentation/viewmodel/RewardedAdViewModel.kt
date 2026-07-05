package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.ads.AdMonetizationManager
import com.clarityboost.app.ads.RewardType
import com.clarityboost.app.ads.AdRewardCreditSystem
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.analytics.AnalyticsEvent
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AdState {
    LOADING, READY, SHOWING, REWARDED, ERROR
}

@HiltViewModel
class RewardedAdViewModel @Inject constructor(
    private val adMonetizationManager: AdMonetizationManager,
    private val adRewardCreditSystem: AdRewardCreditSystem,
    private val analyticsManager: AnalyticsManager
) : ViewModel() {

    private val _imageAdState = MutableStateFlow(AdState.READY)
    val imageAdState: StateFlow<AdState> = _imageAdState.asStateFlow()

    private val _videoAdState = MutableStateFlow(AdState.READY)
    val videoAdState: StateFlow<AdState> = _videoAdState.asStateFlow()

    fun showImageRewardedAd(activity: Activity) {
        _imageAdState.value = AdState.SHOWING
        analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_started", mapOf("type" to "image")))
        adMonetizationManager.showRewardedAd(
            type = RewardType.IMAGE,
            activity = activity,
            onRewarded = { credits ->
                val userId = FirebaseAuth.getInstance().currentUser?.uid
                if (userId != null) {
                    viewModelScope.launch {
                        adRewardCreditSystem.addAdRewardCredits(userId, credits)
                        _imageAdState.value = AdState.REWARDED
                        analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_completed", mapOf("type" to "image")))
                        analyticsManager.logEvent(AnalyticsEvent.Custom("credits_earned_from_ad", mapOf("credits" to credits)))
                    }
                }
            },
            onDismissed = {
                if (_imageAdState.value != AdState.REWARDED) {
                    _imageAdState.value = AdState.READY
                    analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_skipped", mapOf("type" to "image")))
                }
            }
        )
    }

    fun showVideoRewardedAd(activity: Activity) {
        _videoAdState.value = AdState.SHOWING
        analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_started", mapOf("type" to "video")))
        adMonetizationManager.showRewardedAd(
            type = RewardType.VIDEO,
            activity = activity,
            onRewarded = { credits ->
                val userId = FirebaseAuth.getInstance().currentUser?.uid
                if (userId != null) {
                    viewModelScope.launch {
                        adRewardCreditSystem.addAdRewardCredits(userId, credits)
                        _videoAdState.value = AdState.REWARDED
                        analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_completed", mapOf("type" to "video")))
                        analyticsManager.logEvent(AnalyticsEvent.Custom("credits_earned_from_ad", mapOf("credits" to credits)))
                    }
                }
            },
            onDismissed = {
                if (_videoAdState.value != AdState.REWARDED) {
                    _videoAdState.value = AdState.READY
                    analyticsManager.logEvent(AnalyticsEvent.Custom("rewarded_ad_skipped", mapOf("type" to "video")))
                }
            }
        )
    }
}
