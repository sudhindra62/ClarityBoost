package com.clarityboost.app.ads

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.analytics.AnalyticsEvent
import com.clarityboost.app.data.repository.UserRepositoryImpl
import com.clarityboost.app.navigation.RouteTracker
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppOpenAdManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val adSequenceController: AdSequenceController,
    private val userRepository: UserRepositoryImpl,
    private val analyticsManager: AnalyticsManager,
    private val adRevenueTracker: AdRevenueTracker
) : Application.ActivityLifecycleCallbacks, LifecycleEventObserver {

    private var appOpenAd: AppOpenAd? = null
    private var isLoadingAd = false
    private var isShowingAd = false
    private var currentActivity: Activity? = null

    private val application = context as Application
    private val adUnitId = "ca-app-pub-3940256099942544/9257395921" // Test ID

    private var isAdMobInitialized = false

    init {
        application.registerActivityLifecycleCallbacks(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        AdMobInitializerHelper.initialize(context) {
            isAdMobInitialized = true
            loadAd()
        }
    }

    private fun loadAd() {
        if (isLoadingAd || isAdAvailable() || !isAdMobInitialized) return
        isLoadingAd = true
        
        try {
            val request = AdRequest.Builder().build()
            AppOpenAd.load(
                context,
                adUnitId,
                request,
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(ad: AppOpenAd) {
                        appOpenAd = ad
                        appOpenAd?.setOnPaidEventListener { adValue ->
                            adRevenueTracker.onAdRevenue(adValue, adUnitId, "app_open", ad.responseInfo.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                        }
                        isLoadingAd = false
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        isLoadingAd = false
                    }
                }
            )
        } catch (e: Throwable) {
            isLoadingAd = false
        }
    }

    private fun isAdAvailable(): Boolean = appOpenAd != null

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_START) {
            handleAppForeground()
        }
    }

    private fun handleAppForeground() {
        showAdIfAvailable()
    }

    private suspend fun shouldShowAd(): Boolean {
        if (isShowingAd) return false
        
        val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid?.let { userRepository.getUserProfile(it).first() }
        val isPremium = user?.subscriptionType?.lowercase() == "premium"
        
        if (isPremium) return false
        
        val currentRoute = RouteTracker.getCurrentRoute().substringBefore("?")
        if (currentRoute == "enhancement_selection" || currentRoute == "result_screen") return false
        
        if (!adSequenceController.isAdAllowed(AdType.APP_OPEN)) return false
        
        return true
    }

    private fun showAdIfAvailable() {
        if (!isAdAvailable()) {
            loadAd()
            return
        }
        
        val targetActivity = currentActivity ?: return
        if (targetActivity.javaClass.simpleName != "MainActivity") return

        CoroutineScope(Dispatchers.Main).launch {
            if (!shouldShowAd()) return@launch

            appOpenAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    appOpenAd = null
                    isShowingAd = false
                    adSequenceController.setShowingFullscreenAd(false)
                    analyticsManager.logEvent(AnalyticsEvent.Custom("app_open_ad_dismissed"))
                    loadAd()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    appOpenAd = null
                    isShowingAd = false
                    adSequenceController.setShowingFullscreenAd(false)
                    loadAd()
                }

                override fun onAdShowedFullScreenContent() {
                    isShowingAd = true
                    adSequenceController.setShowingFullscreenAd(true)
                    analyticsManager.logEvent(AnalyticsEvent.Custom("app_open_ad_shown"))
                    CoroutineScope(Dispatchers.IO).launch {
                        adSequenceController.recordAdShown(AdType.APP_OPEN)
                    }
                }
            }

            appOpenAd?.show(targetActivity)
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {
        currentActivity = activity
    }

    override fun onActivityResumed(activity: Activity) {
        currentActivity = activity
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {
        if (currentActivity == activity) {
            currentActivity = null
        }
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}
