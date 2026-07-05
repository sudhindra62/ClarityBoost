package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.clarityboost.app.ads.NativeAdLoader
import com.clarityboost.app.ads.NativeAdVisibilityManager
import com.google.android.gms.ads.nativead.NativeAd
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class NativeAdViewModel @Inject constructor(
    private val nativeAdLoader: NativeAdLoader,
    private val visibilityManager: NativeAdVisibilityManager
) : ViewModel() {

    val nativeAd: StateFlow<NativeAd?> = nativeAdLoader.nativeAd
    val isDismissed: StateFlow<Boolean> = visibilityManager.isDismissed

    fun dismissAd() {
        visibilityManager.dismissAd()
    }

    fun shouldShowAd(currentRoute: String, isPremium: Boolean, isOverlayOpen: Boolean = false): Boolean {
        if (isOverlayOpen) return false
        return visibilityManager.shouldShowNativeAd(currentRoute, isPremium)
    }
}
