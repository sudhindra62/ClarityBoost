package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class AnalyticsDebugViewModel @Inject constructor(
    private val analyticsManager: AnalyticsManager,
    private val remoteConfigManager: RemoteConfigManager
) : ViewModel() {

    val events = analyticsManager.debugEvents
    val properties = analyticsManager.debugProperties

    private val _remoteConfig = MutableStateFlow("")
    val remoteConfig: StateFlow<String> = _remoteConfig.asStateFlow()

    private val _onboardingVariant = MutableStateFlow("")
    val onboardingVariant: StateFlow<String> = _onboardingVariant.asStateFlow()

    private val _subscriptionVariant = MutableStateFlow("")
    val subscriptionVariant: StateFlow<String> = _subscriptionVariant.asStateFlow()

    private val _homeCtaVariant = MutableStateFlow("")
    val homeCtaVariant: StateFlow<String> = _homeCtaVariant.asStateFlow()

    init {
        val config = remoteConfigManager.currentConfig
        _remoteConfig.value = config.toString()
        _onboardingVariant.value = config.onboardingVariant
        _subscriptionVariant.value = config.subscriptionScreenVariant
        _homeCtaVariant.value = config.homeCtaText
    }

    fun clearData() {
        analyticsManager.clearDebugData()
    }
}
