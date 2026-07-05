package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.repository.ReferralRepository
import com.clarityboost.app.domain.repository.UserRepository
import com.clarityboost.app.domain.usecase.ApplyReferralCodeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class UpdateState {
    IDLE, LOADING, SUCCESS, ERROR
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val referralRepository: ReferralRepository,
    private val applyReferralCodeUseCase: ApplyReferralCodeUseCase,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _userProfile = MutableStateFlow<UserModel?>(null)
    val userProfile: StateFlow<UserModel?> = _userProfile.asStateFlow()

    private val _storageUsedMb = MutableStateFlow(0f)
    val storageUsedMb: StateFlow<Float> = _storageUsedMb.asStateFlow()

    private val _totalEnhancements = MutableStateFlow(0)
    val totalEnhancements: StateFlow<Int> = _totalEnhancements.asStateFlow()

    private val _referralCode = MutableStateFlow<String?>(null)
    val referralCode: StateFlow<String?> = _referralCode.asStateFlow()

    private val _referralCount = MutableStateFlow(0)
    val referralCount: StateFlow<Int> = _referralCount.asStateFlow()

    private val _updateNameState = MutableStateFlow(UpdateState.IDLE)
    val updateNameState: StateFlow<UpdateState> = _updateNameState.asStateFlow()

    private val _applyReferralState = MutableStateFlow(UpdateState.IDLE)
    val applyReferralState: StateFlow<UpdateState> = _applyReferralState.asStateFlow()

    private var versionTapCount = 0
    private val _navigateToDebug = MutableStateFlow(false)
    val navigateToDebug: StateFlow<Boolean> = _navigateToDebug.asStateFlow()

    fun onVersionTapped() {
        if (com.clarityboost.app.BuildConfig.DEBUG) {
            versionTapCount++
            if (versionTapCount >= 5) {
                versionTapCount = 0
                _navigateToDebug.value = true
            }
        }
    }

    fun onDebugNavigated() {
        _navigateToDebug.value = false
    }

    fun loadProfile(userId: String) {
        viewModelScope.launch {
            userRepository.getUserProfile(userId)
                .catch { /* ignore */ }
                .collectLatest { user ->
                _userProfile.value = user
                _totalEnhancements.value = user?.totalEnhancements ?: 0
                _referralCode.value = user?.referralCode
                
                // If user doesn't have a referral code yet, let's generate it
                if (user?.referralCode.isNullOrEmpty() && user != null) {
                    referralRepository.generateReferralCode(userId)
                }
            }
        }

        viewModelScope.launch {
            processingHistoryRepository.getStorageUsed(userId)
                .catch { /* ignore */ }
                .collectLatest { bytes ->
                _storageUsedMb.value = bytes / (1024f * 1024f) // Convert bytes to MB
            }
        }

        viewModelScope.launch {
            referralRepository.getReferralCount(userId)
                .catch { /* ignore */ }
                .collectLatest { count ->
                _referralCount.value = count
            }
        }
    }

    fun updateDisplayName(userId: String, newName: String) {
        viewModelScope.launch {
            _updateNameState.value = UpdateState.LOADING
            val result = userRepository.updateDisplayName(userId, newName)
            if (result.isSuccess) {
                _updateNameState.value = UpdateState.SUCCESS
            } else {
                _updateNameState.value = UpdateState.ERROR
            }
        }
    }

    fun applyReferralCode(userId: String, code: String) {
        viewModelScope.launch {
            _applyReferralState.value = UpdateState.LOADING
            val result = applyReferralCodeUseCase(userId, code)
            if (result.isSuccess) {
                _applyReferralState.value = UpdateState.SUCCESS
            } else {
                _applyReferralState.value = UpdateState.ERROR
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }
}
