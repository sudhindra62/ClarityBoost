package com.clarityboost.app.presentation.viewmodel

import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.analytics.AnalyticsManager
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.error.CrashReporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PrivacySettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analyticsManager: AnalyticsManager,
    private val crashReporter: CrashReporter,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val prefs: SharedPreferences = context.getSharedPreferences("privacy_prefs", Context.MODE_PRIVATE)

    private val _analyticsEnabled = MutableStateFlow(prefs.getBoolean("analytics_enabled", true))
    val analyticsEnabled: StateFlow<Boolean> = _analyticsEnabled.asStateFlow()

    private val _crashlyticsEnabled = MutableStateFlow(prefs.getBoolean("crashlytics_enabled", true))
    val crashlyticsEnabled: StateFlow<Boolean> = _crashlyticsEnabled.asStateFlow()

    fun toggleAnalytics(enabled: Boolean) {
        _analyticsEnabled.value = enabled
        prefs.edit().putBoolean("analytics_enabled", enabled).apply()
        analyticsManager.setAnalyticsCollectionEnabled(enabled)
    }

    fun toggleCrashlytics(enabled: Boolean) {
        _crashlyticsEnabled.value = enabled
        prefs.edit().putBoolean("crashlytics_enabled", enabled).apply()
        crashReporter.setCrashlyticsCollectionEnabled(enabled)
    }

    fun deleteAccount() {
        viewModelScope.launch {
            authRepository.deleteAccount()
        }
    }
}
