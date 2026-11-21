package com.clarityboost.app.ads

import android.app.Activity
import android.content.Context
import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.data.repository.UserRepositoryImpl
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmartInterstitialManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val adSequenceController: AdSequenceController,
    private val adPrefs: AdPreferencesManager,
    private val userRepository: UserRepositoryImpl,
    private val adRewardCreditSystem: AdRewardCreditSystem,
    private val analyticsManager: AnalyticsManager,
    private val adRevenueTracker: AdRevenueTracker
) {
    private var rewardedInterstitialAd: RewardedInterstitialAd? = null
    private var isLoading = false
    private val adUnitId = "ca-app-pub-3940256099942544/5354046379" // Test ID

    private val _showPrompt = MutableStateFlow(false)
    val showPrompt: StateFlow<Boolean> = _showPrompt.asStateFlow()

    init {
        loadAd()
    }

    private fun loadAd() {
        if (rewardedInterstitialAd != null || isLoading) return
        isLoading = true

        try {
            RewardedInterstitialAd.load(
                context,
                adUnitId,
                AdRequest.Builder().build(),
                object : RewardedInterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedInterstitialAd) {
                        rewardedInterstitialAd = ad
                        rewardedInterstitialAd?.setOnPaidEventListener { adValue ->
                            adRevenueTracker.onAdRevenue(adValue, adUnitId, "rewarded_interstitial", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                        }
                        isLoading = false
                    }
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoading = false
                    }
                }
            )
        } catch (e: Exception) {
            isLoading = false
        }
    }

    suspend fun checkAndTriggerPrompt() {
        val count = adPrefs.incrementEnhancementCount()
        
        // Every 3rd enhancement
        if (count > 0 && count % 3 == 0) {
            val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let { userRepository.getUserProfile(it).first() }
            val isPremium = user?.subscriptionType?.lowercase() == "premium"
            
            if (isPremium) return
            
            if (rewardedInterstitialAd != null && adSequenceController.isAdAllowed(AdType.REWARDED_INTERSTITIAL)) {
                _showPrompt.value = true
            }
        }
    }

    fun dismissPrompt() {
        _showPrompt.value = false
    }

    fun showAd(activity: Activity) {
        _showPrompt.value = false
        val ad = rewardedInterstitialAd
        if (ad == null) {
            loadAd()
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                adSequenceController.setShowingFullscreenAd(true)
                CoroutineScope(Dispatchers.IO).launch {
                    adSequenceController.recordAdShown(AdType.REWARDED_INTERSTITIAL)
                }
                analyticsManager.logEvent(AnalyticsEvent.Custom("smart_interstitial_shown"))
            }

            override fun onAdDismissedFullScreenContent() {
                rewardedInterstitialAd = null
                adSequenceController.setShowingFullscreenAd(false)
                loadAd()
            }

            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                rewardedInterstitialAd = null
                adSequenceController.setShowingFullscreenAd(false)
                loadAd()
            }
        }

        ad.show(activity) { _ ->
            // Grant 1 credit
            CoroutineScope(Dispatchers.IO).launch {
                val userId = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                if (userId != null) {
                    adRewardCreditSystem.addAdRewardCredits(userId, 1)
                    analyticsManager.logEvent(AnalyticsEvent.Custom("smart_interstitial_rewarded"))
                }
            }
        }
    }
}
