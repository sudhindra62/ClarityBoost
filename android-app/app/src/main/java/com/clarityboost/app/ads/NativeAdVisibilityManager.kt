package com.clarityboost.app.ads

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NativeAdVisibilityManager @Inject constructor() {

    private val scope = CoroutineScope(Dispatchers.Main)
    private var dismissJob: Job? = null
    
    private val _isDismissed = MutableStateFlow(false)
    val isDismissed: StateFlow<Boolean> = _isDismissed.asStateFlow()

    fun dismissAd() {
        dismissJob?.cancel()
        _isDismissed.value = true
        dismissJob = scope.launch {
            delay(5 * 60 * 1000L) // Hide for 5 minutes
            _isDismissed.value = false
        }
    }

    fun shouldShowNativeAd(currentRoute: String, isPremium: Boolean): Boolean {
        if (isPremium) return false
        if (_isDismissed.value) return false
        
        val baseRoute = currentRoute.substringBefore("?")
        
        val allowedRoutes = listOf("home", "history_screen", "user_profile", "notification_settings_screen", "history", "profile")
        val blockedRoutes = listOf("enhance_screen", "enhancement_selection", "result_screen", "subscription_screen", "auth_screen", "login", "register")

        if (blockedRoutes.contains(baseRoute)) return false
        return allowedRoutes.contains(baseRoute) || currentRoute.contains("home")
    }
}
