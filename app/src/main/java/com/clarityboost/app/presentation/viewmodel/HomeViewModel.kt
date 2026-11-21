package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.AppConfig
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.UserRepository
import com.clarityboost.app.domain.usecase.CheckAppConfigUseCase
import com.clarityboost.app.domain.usecase.GetProcessingHistoryUseCase
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.model.CreditBreakdown
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.clarityboost.app.remoteconfig.RemoteConfigManager
import com.clarityboost.app.remoteconfig.FeatureFlagManager
import com.clarityboost.app.data.billing.BoostStatusManager
import com.clarityboost.app.remoteconfig.SeasonalOfferManager

import com.clarityboost.app.data.billing.BillingManager

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val getProcessingHistoryUseCase: GetProcessingHistoryUseCase,
    private val checkAppConfigUseCase: CheckAppConfigUseCase,
    private val creditManager: CreditManager,
    private val performanceTracker: PerformanceTracker,
    private val remoteConfigManager: RemoteConfigManager,
    val featureFlagManager: FeatureFlagManager,
    val boostStatusManager: BoostStatusManager,
    val seasonalOfferManager: SeasonalOfferManager,
    val billingManager: BillingManager
) : ViewModel() {

    private val _userProfile = MutableStateFlow<UserModel?>(null)
    val userProfile: StateFlow<UserModel?> = _userProfile.asStateFlow()

    private val _recentJobs = MutableStateFlow<List<ProcessingHistory>>(emptyList())
    val recentJobs: StateFlow<List<ProcessingHistory>> = _recentJobs.asStateFlow()

    private val _creditsRemaining = MutableStateFlow(0)
    val creditsRemaining: StateFlow<Int> = _creditsRemaining.asStateFlow()

    private val _bonusCredits = MutableStateFlow(0)
    val bonusCredits: StateFlow<Int> = _bonusCredits.asStateFlow()
    
    private val _creditBreakdown = MutableStateFlow<CreditBreakdown?>(null)
    val creditBreakdown: StateFlow<CreditBreakdown?> = _creditBreakdown.asStateFlow()

    private val _appConfig = MutableStateFlow<AppConfig?>(null)
    val appConfig: StateFlow<AppConfig?> = _appConfig.asStateFlow()

    private val _showMaintenanceBanner = MutableStateFlow(false)
    val showMaintenanceBanner: StateFlow<Boolean> = _showMaintenanceBanner.asStateFlow()
    
    val maintenanceMessage: String
        get() = featureFlagManager.getMaintenanceMessage()

    val homeCtaText: String
        get() = remoteConfigManager.currentConfig.homeCtaText

    fun addBonusCredits(userId: String, amount: Int) {
        viewModelScope.launch {
            userRepository.addBonusCredits(userId, amount)
        }
    }

    
    private var initializedUserId: String? = null

    fun initialize(userId: String) {
        if (initializedUserId == userId) return
        initializedUserId = userId
        
        val trace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_FIRESTORE_FIRST_LOAD)
        var isFirstLoad = true
        
        viewModelScope.launch {
            userRepository.getUserProfile(userId)
                .catch { 
                    if (isFirstLoad) {
                        performanceTracker.stopTrace(trace)
                        isFirstLoad = false
                    }
                }
                .collectLatest { user ->
                    if (isFirstLoad) {
                        performanceTracker.stopTrace(trace)
                        isFirstLoad = false
                    }
                    _userProfile.value = user
                    _creditsRemaining.value = user?.dailyCredits ?: 5
                    _bonusCredits.value = user?.bonusCredits ?: 0
                }
        }

        viewModelScope.launch {
            creditManager.getCreditBreakdown(userId)
                .catch { /* ignore */ }
                .collectLatest { breakdown ->
                    _creditBreakdown.value = breakdown
                }
        }

        viewModelScope.launch {
            getProcessingHistoryUseCase(userId)
                .catch { emit(emptyList()) }
                .collectLatest { jobs ->
                    _recentJobs.value = jobs.take(5)
                }
        }

        viewModelScope.launch {
            checkAppConfigUseCase()
                .catch { 
                    // Fallback to remote config if firestore fails
                    _showMaintenanceBanner.value = featureFlagManager.isMaintenanceModeActive()
                }
                .collectLatest { config ->
                    _appConfig.value = config
                    _showMaintenanceBanner.value = config.maintenanceMode || featureFlagManager.isMaintenanceModeActive()
                }
        }
    }
}
