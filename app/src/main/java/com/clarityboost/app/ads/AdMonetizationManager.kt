package com.clarityboost.app.ads

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.gms.ads.nativead.NativeAd.OnNativeAdLoadedListener
import com.google.android.gms.ads.nativead.NativeAdOptions.ADCHOICES_TOP_RIGHT
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Date

enum class RewardType {
    IMAGE, VIDEO
}

enum class AdType {
    REWARDED_IMAGE, REWARDED_VIDEO, REWARDED_INTERSTITIAL, APP_OPEN, NATIVE, BANNER
}

@Singleton
class AdMonetizationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val adRevenueTracker: AdRevenueTracker
) {

    private var isPremium = false
    private var isInitialized = false

    private var rewardedImageAd: RewardedAd? = null
    private var rewardedVideoAd: RewardedAd? = null
    private var rewardedInterstitialAd: RewardedInterstitialAd? = null
    private var appOpenAd: AppOpenAd? = null
    private var nativeAd: NativeAd? = null

    private var lastAppOpenAdTime = 0L

    private var isAdMobInitialized = false

    fun initialize() {
        if (isInitialized) return
        isInitialized = true

        AdMobInitializerHelper.initialize(context) {
            isAdMobInitialized = true
            loadAllAds()
        }

        observePremiumStatus()
    }

    private fun observePremiumStatus() {
        val auth = FirebaseAuth.getInstance()
        val userId = auth.currentUser?.uid
        if (userId != null) {
            val db = FirebaseFirestore.getInstance()
            db.collection("users").document(userId)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && snapshot.exists()) {
                        val subType = snapshot.getString("subscriptionType")
                        isPremium = (subType == "premium")
                    } else {
                        isPremium = false
                    }
                }
        }
    }

    fun loadAllAds() {
        if (isPremium || !isAdMobInitialized) return

        kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            kotlinx.coroutines.delay(1000) // Yield main thread during initial activity render
            loadRewardedAd(AdType.REWARDED_IMAGE)
            kotlinx.coroutines.delay(500)
            loadNativeAd()
            kotlinx.coroutines.delay(500)
            loadRewardedAd(AdType.REWARDED_VIDEO)
            kotlinx.coroutines.delay(500)
            loadRewardedInterstitialAd()
            loadAppOpenAd()
        }
    }

    private fun loadRewardedAd(type: AdType) {
        if (isPremium || !isAdMobInitialized) return
        val adUnit = if (type == AdType.REWARDED_IMAGE) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-3940256099942544/5224354917"
        
        RewardedAd.load(
            context,
            adUnit,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    if (type == AdType.REWARDED_IMAGE) {
                        rewardedImageAd = ad
                    } else {
                        rewardedVideoAd = ad
                    }
                    ad.setOnPaidEventListener { adValue ->
                         adRevenueTracker.onAdRevenue(adValue, adUnit, "rewarded", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    if (type == AdType.REWARDED_IMAGE) rewardedImageAd = null
                    else rewardedVideoAd = null
                }
            }
        )
    }

    private fun loadRewardedInterstitialAd() {
        if (isPremium || !isAdMobInitialized) return
        val adUnitId = "ca-app-pub-3940256099942544/5354046379"
        RewardedInterstitialAd.load(
            context,
            adUnitId,
            AdRequest.Builder().build(),
            object : RewardedInterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedInterstitialAd) {
                    rewardedInterstitialAd = ad
                    ad.setOnPaidEventListener { adValue ->
                        adRevenueTracker.onAdRevenue(adValue, adUnitId, "rewarded_interstitial", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedInterstitialAd = null
                }
            }
        )
    }

    private fun loadAppOpenAd() {
        if (isPremium || !isAdMobInitialized) return
        val adUnitId = "ca-app-pub-3940256099942544/3419835294"
        AppOpenAd.load(
            context,
            adUnitId,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    ad.setOnPaidEventListener { adValue ->
                        adRevenueTracker.onAdRevenue(adValue, adUnitId, "app_open", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                    }
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                }
            }
        )
    }

    private fun loadNativeAd() {
        if (isPremium || !isAdMobInitialized) return
        val adUnitId = "ca-app-pub-3940256099942544/2247696110"
        val builder = com.google.android.gms.ads.AdLoader.Builder(context, adUnitId)
        builder.forNativeAd { ad ->
            nativeAd = ad
            ad.setOnPaidEventListener { adValue ->
                adRevenueTracker.onAdRevenue(adValue, adUnitId, "native", ad.responseInfo?.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
            }
        }
        val adOptions = NativeAdOptions.Builder()
            .setAdChoicesPlacement(ADCHOICES_TOP_RIGHT)
            .build()
        builder.withNativeAdOptions(adOptions)
        val adLoader = builder.build()
        adLoader.loadAd(AdRequest.Builder().build())
    }

    fun isAdReady(type: AdType): Boolean {
        if (isPremium) return false
        return when (type) {
            AdType.REWARDED_IMAGE -> rewardedImageAd != null
            AdType.REWARDED_VIDEO -> rewardedVideoAd != null
            AdType.REWARDED_INTERSTITIAL -> rewardedInterstitialAd != null
            AdType.APP_OPEN -> appOpenAd != null
            AdType.NATIVE -> nativeAd != null
            AdType.BANNER -> true
        }
    }

    fun showRewardedAd(type: RewardType, activity: Activity, onRewarded: (credits: Int) -> Unit, onDismissed: () -> Unit) {
        if (isPremium) {
            onDismissed()
            return
        }
        
        val ad = if (type == RewardType.IMAGE) rewardedImageAd else rewardedVideoAd
        val adType = if (type == RewardType.IMAGE) AdType.REWARDED_IMAGE else AdType.REWARDED_VIDEO
        
        if (ad == null) {
            onDismissed()
            loadRewardedAd(adType)
            return
        }
        
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (type == RewardType.IMAGE) rewardedImageAd = null
                else rewardedVideoAd = null
                loadRewardedAd(adType)
                onDismissed()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                if (type == RewardType.IMAGE) rewardedImageAd = null
                else rewardedVideoAd = null
                onDismissed()
            }
        }
        
        val rewardCredits = if (type == RewardType.IMAGE) 2 else 1
        ad.show(activity) {
            onRewarded(rewardCredits)
        }
    }

    fun showRewardedInterstitial(activity: Activity, onRewarded: (credits: Int) -> Unit) {
        if (isPremium || rewardedInterstitialAd == null) return
        
        rewardedInterstitialAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedInterstitialAd = null
                loadRewardedInterstitialAd()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                rewardedInterstitialAd = null
            }
        }
        
        rewardedInterstitialAd?.show(activity) {
            onRewarded(1)
        }
    }

    fun shouldShowAppOpenAd(): Boolean {
        if (isPremium) return false
        val currentTime = Date().time
        val hoursPassed = (currentTime - lastAppOpenAdTime) / (1000 * 60 * 60)
        return hoursPassed >= 4 && isAdReady(AdType.APP_OPEN)
    }

    fun showAppOpenAd(activity: Activity, onDismissed: () -> Unit) {
        if (isPremium || !shouldShowAppOpenAd()) {
            onDismissed()
            return
        }
        
        val ad = appOpenAd
        if (ad == null) {
            onDismissed()
            return
        }
        
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                appOpenAd = null
                lastAppOpenAdTime = Date().time
                loadAppOpenAd()
                onDismissed()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                appOpenAd = null
                onDismissed()
            }
        }
        
        ad.show(activity)
    }

    fun getNativeAd(): NativeAd? {
        if (isPremium) return null
        return nativeAd
    }

    fun getBannerAdView(context: Context): AdView? {
        if (isPremium || !isAdMobInitialized) return null
        val adView = AdView(context)
        adView.adUnitId = "ca-app-pub-3940256099942544/6300978111"
        
        // Get adaptive ad size
        val widthPixels = context.resources.displayMetrics.widthPixels.toFloat()
        val density = context.resources.displayMetrics.density
        
        val adWidth = (widthPixels / density).toInt()
        val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidth)
        
        adView.setAdSize(adSize)
        adView.loadAd(AdRequest.Builder().build())
        
        return adView
    }
}
