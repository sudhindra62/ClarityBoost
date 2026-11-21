package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.local.AppPreferencesManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.clarityboost.app.remoteconfig.RemoteConfigManager

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val dataStoreManager: AppPreferencesManager,
    private val remoteConfigManager: RemoteConfigManager
) : ViewModel() {

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    val onboardingVariant: String
        get() = remoteConfigManager.currentConfig.onboardingVariant

    fun setCurrentPage(page: Int) {
        _currentPage.value = page
    }

    fun saveOnboardingCompletion(completed: Boolean) {
        viewModelScope.launch {
            dataStoreManager.saveOnboardingCompleted(completed)
        }
    }

    suspend fun hasCompletedOnboarding(): Boolean {
        return dataStoreManager.hasCompletedOnboarding().first()
    }
}
