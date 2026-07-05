package com.clarityboost.app.presentation.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.repository.NotificationPreferencesRepository
import com.clarityboost.app.domain.model.NotificationPreferences
import com.clarityboost.app.notification.NotificationBuilder
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationPreferencesViewModel @Inject constructor(
    private val repository: NotificationPreferencesRepository,
    private val notificationBuilder: NotificationBuilder,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val userId: String? get() = auth.currentUser?.uid

    private val _preferences = MutableStateFlow(NotificationPreferences())
    val preferences: StateFlow<NotificationPreferences> = _preferences.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadPreferences()
    }

    private fun loadPreferences() {
        val currentUserId = userId
        if (currentUserId != null) {
            viewModelScope.launch {
                repository.getPreferences(currentUserId).collectLatest { prefs ->
                    _preferences.value = prefs
                    _isLoading.value = false
                }
            }
        } else {
            _isLoading.value = false
        }
    }

    fun updatePreference(key: String, value: Boolean) {
        val currentUserId = userId ?: return
        viewModelScope.launch {
            // Optimistic update
            val currentPrefs = _preferences.value
            _preferences.value = when (key) {
                "notifEnhancementComplete" -> currentPrefs.copy(notifEnhancementComplete = value)
                "notifEnhancementFailed" -> currentPrefs.copy(notifEnhancementFailed = value)
                "notifCreditsLow" -> currentPrefs.copy(notifCreditsLow = value)
                "notifCreditsReset" -> currentPrefs.copy(notifCreditsReset = value)
                "notifSubscriptionAlerts" -> currentPrefs.copy(notifSubscriptionAlerts = value)
                "notifPromotions" -> currentPrefs.copy(notifPromotions = value)
                "notifQuietHoursEnabled" -> currentPrefs.copy(notifQuietHoursEnabled = value)
                else -> currentPrefs
            }
            repository.updatePreference(currentUserId, key, value)
        }
    }

    fun updateQuietHours(start: Int, end: Int) {
        val currentUserId = userId ?: return
        viewModelScope.launch {
            _preferences.value = _preferences.value.copy(
                notifQuietHoursStart = start,
                notifQuietHoursEnd = end
            )
            repository.updateQuietHours(currentUserId, start, end)
        }
    }

    fun testNotification() {
        // Send a test complete notification
        notificationBuilder.buildSystemAlertNotification(
            "Test Notification",
            "This is a test to verify your settings."
        )
    }

    fun openSystemNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
