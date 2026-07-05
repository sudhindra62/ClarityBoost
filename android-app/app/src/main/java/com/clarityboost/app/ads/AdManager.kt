package com.clarityboost.app.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.clarityboost.app.BuildConfig
import com.clarityboost.app.data.repository.UserRepositoryImpl
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdManager @Inject constructor(
    private val adRevenueTracker: AdRevenueTracker
) {
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null

    private var isPremium = false
    
    private var sessionDismissCount = 0
    private val _showBoostOffer = MutableStateFlow(false)
    val showBoostOffer: StateFlow<Boolean> = _showBoostOffer.asStateFlow()

    // Observes Firestore subscription status
    val isPremiumUser: Flow<Boolean> = callbackFlow {
        val auth = FirebaseAuth.getInstance()
        var listenerRegistration: ListenerRegistration? = null
        
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            listenerRegistration?.remove()
            val userId = firebaseAuth.currentUser?.uid
            if (userId != null) {
                val db = FirebaseFirestore.getInstance()
                listenerRegistration = db.collection("users").document(userId)
                    .addSnapshotListener { snapshot, error ->
                        if (error == null && snapshot != null && snapshot.exists()) {
                            val subType = snapshot.getString("subscriptionType")
                            trySend(subType == "premium")
                        } else {
                            trySend(false)
                        }
                    }
            } else {
                trySend(false)
            }
        }
        
        auth.addAuthStateListener(listener)
        awaitClose {
            auth.removeAuthStateListener(listener)
            listenerRegistration?.remove()
        }
    }

    private var isAdMobInitialized = false

    fun initialize(context: Context, coroutineScope: kotlinx.coroutines.CoroutineScope) {
        AdMobInitializerHelper.initialize(context) {
            isAdMobInitialized = true
        }
        
        // Keep a local copy of premium status to avoid showing ads to premium users synchronously
        coroutineScope.launch {
            isPremiumUser.collect { premium ->
                isPremium = premium
            }
        }
    }

    fun loadBannerAd(context: Context, adUnitId: String = BuildConfig.ADMOB_BANNER_ID, adListener: com.google.android.gms.ads.AdListener? = null): AdView? {
        if (isPremium || !isAdMobInitialized) return null

        val adView = AdView(context)
        
        val widthPixels = context.resources.displayMetrics.widthPixels.toFloat()
        val density = context.resources.displayMetrics.density
        
        val adWidth = (widthPixels / density).toInt()
        val adSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, adWidth)
        
        adView.setAdSize(adSize)
        adView.adUnitId = adUnitId
        
        if (adListener != null) {
            adView.adListener = adListener
        }
        
        adView.setOnPaidEventListener { adValue ->
            adRevenueTracker.onAdRevenue(adValue, adUnitId, "banner", adView.responseInfo?.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
        }
        
        val adRequest = AdRequest.Builder().build()
        adView.loadAd(adRequest)
        return adView
    }

    fun loadInterstitialAd(context: Context) {
        if (isPremium || !isAdMobInitialized) return

        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            context,
            BuildConfig.ADMOB_INTERSTITIAL_ID,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    interstitialAd = null
                }

                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    ad.setOnPaidEventListener { adValue ->
                        adRevenueTracker.onAdRevenue(adValue, BuildConfig.ADMOB_INTERSTITIAL_ID, "interstitial", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                    }
                }
            }
        )
    }

    fun showInterstitialAd(activity: Activity, onDismissed: () -> Unit) {
        if (isPremium) {
            onDismissed()
            return
        }

        interstitialAd?.let { ad ->
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    sessionDismissCount++
                    if (sessionDismissCount == 2) {
                        _showBoostOffer.value = true
                    }
                    onDismissed()
                    loadInterstitialAd(activity) // Preload next
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    interstitialAd = null
                    onDismissed()
                }
            }
            ad.show(activity)
        } ?: run {
            onDismissed()
        }
    }
    
    fun dismissBoostOffer() {
        _showBoostOffer.value = false
    }

    fun loadRewardedAd(context: Context) {
        if (isPremium || !isAdMobInitialized) return

        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            context,
            BuildConfig.ADMOB_REWARDED_ID,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    rewardedAd = null
                }

                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    ad.setOnPaidEventListener { adValue ->
                        adRevenueTracker.onAdRevenue(adValue, BuildConfig.ADMOB_REWARDED_ID, "rewarded", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                    }
                }
            }
        )
    }

    fun showRewardedAd(activity: Activity, onRewarded: (Int) -> Unit, onDismissed: () -> Unit) {
        if (isPremium) {
            onDismissed()
            return
        }

        rewardedAd?.let { ad ->
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    rewardedAd = null
                    onDismissed()
                    loadRewardedAd(activity) // Preload next
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    rewardedAd = null
                    onDismissed()
                }
            }

            ad.show(activity) { rewardItem ->
                // Call onRewarded with credits
                onRewarded(rewardItem.amount)
            }
        } ?: run {
            onDismissed()
        }
    }
}
