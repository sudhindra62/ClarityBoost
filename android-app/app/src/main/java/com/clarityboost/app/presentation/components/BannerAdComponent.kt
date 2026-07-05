package com.clarityboost.app.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.clarityboost.app.ads.AdManager
import com.clarityboost.app.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import android.content.Context

sealed class AdLoadingState {
    object Loading : AdLoadingState()
    data class Loaded(val view: android.view.View) : AdLoadingState()
    object Failed : AdLoadingState()
}

@Composable
fun BannerAdComponent(
    adManager: AdManager,
    modifier: Modifier = Modifier
) {
    val isPremium by adManager.isPremiumUser.collectAsState(initial = false)
    var adState by remember { mutableStateOf<AdLoadingState>(AdLoadingState.Loading) }

    if (!isPremium) {
        if (adState != AdLoadingState.Failed) {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(if (adState == AdLoadingState.Loading) 50.dp else androidx.compose.ui.unit.Dp.Unspecified)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { context ->
                        val listener = object : AdListener() {
                            override fun onAdLoaded() {
                                adState = AdLoadingState.Loaded(android.view.View(context))
                            }
                            override fun onAdFailedToLoad(p0: LoadAdError) {
                                adState = AdLoadingState.Failed
                            }
                        }
                        
                        val adView = adManager.loadBannerAd(context, BuildConfig.ADMOB_BANNER_ID, listener)
                        
                        if (adView == null) {
                            adState = AdLoadingState.Failed
                        }
                        
                        adView ?: android.view.View(context)
                    }
                )
            }
        }
    }
}
