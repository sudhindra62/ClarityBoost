package com.clarityboost.app.ads

import android.content.Context
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.LinkedList
import java.util.Queue
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NativeAdLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val adRevenueTracker: AdRevenueTracker
) {
    private val scope = CoroutineScope(Dispatchers.Main)
    
    private val _nativeAd = MutableStateFlow<NativeAd?>(null)
    val nativeAd: StateFlow<NativeAd?> = _nativeAd.asStateFlow()

    private val adQueue: Queue<NativeAd> = LinkedList()
    private var isLoading = false
    private val adUnitId = "ca-app-pub-3940256099942544/2247696110" // Test Ad Unit ID

    init {
        startRefreshTimer()
        preloadAds()
    }

    private fun preloadAds() {
        if (adQueue.size >= 2 || isLoading) return
        isLoading = true

        val builder = AdLoader.Builder(context, adUnitId)
            .forNativeAd { ad ->
                ad.setOnPaidEventListener { adValue ->
                    adRevenueTracker.onAdRevenue(adValue, adUnitId, "native", ad.responseInfo?.loadedAdapterResponseInfo?.adapterClassName ?: "AdMob")
                }
                adQueue.offer(ad)
                isLoading = false
                
                if (_nativeAd.value == null) {
                    _nativeAd.value = adQueue.poll()
                }
                
                preloadAds() // load next if needed
            }
            .withAdListener(object : com.google.android.gms.ads.AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    isLoading = false
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    .build()
            )
            .build()
            
        builder.loadAd(AdRequest.Builder().build())
    }

    private fun startRefreshTimer() {
        scope.launch {
            while (true) {
                delay(60_000L) // Refresh every 60 seconds
                if (adQueue.isNotEmpty()) {
                    val oldAd = _nativeAd.value
                    _nativeAd.value = adQueue.poll()
                    oldAd?.destroy()
                }
                preloadAds()
            }
        }
    }
}
