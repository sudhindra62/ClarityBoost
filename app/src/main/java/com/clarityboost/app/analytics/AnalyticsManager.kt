package com.clarityboost.app.analytics

import com.clarityboost.app.error.AppLogger
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AnalyticsManager @Inject constructor(
    private val firebaseAnalytics: FirebaseAnalytics
) {
    private val _debugEvents = MutableStateFlow<List<String>>(emptyList())
    val debugEvents: StateFlow<List<String>> = _debugEvents.asStateFlow()

    private val _debugProperties = MutableStateFlow<Map<String, String>>(emptyMap())
    val debugProperties: StateFlow<Map<String, String>> = _debugProperties.asStateFlow()

    fun logEvent(event: AnalyticsEvent) {
        try {
            firebaseAnalytics.logEvent(event.eventName, event.toBundle())
            _debugEvents.value = _debugEvents.value + "${event.eventName}: ${event.toBundle()}"
        } catch (e: Exception) {
            AppLogger.e("AnalyticsManager", "Failed to log event: ${event.eventName}", e)
        }
    }

    fun setUserProperty(name: String, value: String?) {
        try {
            firebaseAnalytics.setUserProperty(name, value)
            if (value != null) {
                _debugProperties.value = _debugProperties.value + (name to value)
            } else {
                _debugProperties.value = _debugProperties.value - name
            }
        } catch (e: Exception) {
            AppLogger.e("AnalyticsManager", "Failed to set user property: $name", e)
        }
    }

    fun setAnalyticsCollectionEnabled(enabled: Boolean) {
        try {
            firebaseAnalytics.setAnalyticsCollectionEnabled(enabled)
        } catch (e: Exception) {
            AppLogger.e("AnalyticsManager", "Failed to set analytics collection enabled: $enabled", e)
        }
    }

    fun clearDebugData() {
        _debugEvents.value = emptyList()
        _debugProperties.value = emptyMap()
    }
}
