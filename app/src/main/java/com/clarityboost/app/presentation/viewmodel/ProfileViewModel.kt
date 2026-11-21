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

sealed interface ProfileUiState {
    object Loading : ProfileUiState
    data class Success(
        val profile: UserModel,
        val isGuest: Boolean
    ) : ProfileUiState
    data class Error(
        val message: String,
        val canRetry: Boolean
    ) : ProfileUiState
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val referralRepository: ReferralRepository,
    private val applyReferralCodeUseCase: ApplyReferralCodeUseCase,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val defaultGuestProfile = UserModel(
        userId = "guest_user",
        email = "guest@clarityboost.app",
        displayName = "Guest User",
        dailyCredits = 5
    )

    private val _uiState = MutableStateFlow<ProfileUiState>(ProfileUiState.Success(defaultGuestProfile, isGuest = true))
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    private val _userProfile = MutableStateFlow<UserModel?>(defaultGuestProfile)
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

    private var initializedUserId: String? = null

    fun loadProfile(userId: String) {
        val effectiveUserId = if (userId.isBlank()) "guest_user" else userId
        if (initializedUserId == effectiveUserId && _uiState.value is ProfileUiState.Success) return
        initializedUserId = effectiveUserId

        if (effectiveUserId == "guest_user" || effectiveUserId == "guest") {
            _userProfile.value = defaultGuestProfile
            _referralCode.value = "GUEST"
            _referralCount.value = 0
            _uiState.value = ProfileUiState.Success(defaultGuestProfile, isGuest = true)
            viewModelScope.launch {
                processingHistoryRepository.getStorageUsed("guest_user")
                    .catch { emit(0L) }
                    .collectLatest { bytes ->
                        _storageUsedMb.value = bytes / (1024f * 1024f)
                    }
            }
            viewModelScope.launch {
                processingHistoryRepository.getJobHistory("guest_user")
                    .catch { /* ignore */ }
                    .collectLatest { list ->
                        _totalEnhancements.value = list.size
                    }
            }
            return
        }

        if (_uiState.value !is ProfileUiState.Success) {
            _uiState.value = ProfileUiState.Loading
        }

        viewModelScope.launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(5000L) {
                    userRepository.getUserProfile(effectiveUserId)
                        .catch { _ ->
                            val fbUser = authRepository.getCurrentUser()
                            val fallback: UserModel = if (fbUser != null) {
                                UserModel(
                                    userId = fbUser.uid,
                                    email = fbUser.email ?: "",
                                    displayName = fbUser.displayName ?: "User",
                                    photoUrl = fbUser.photoUrl?.toString(),
                                    dailyCredits = 5
                                )
                            } else {
                                defaultGuestProfile
                            }
                            _userProfile.value = fallback
                            _uiState.value = ProfileUiState.Success(fallback, isGuest = (fallback.userId == "guest_user"))
                        }
                        .collectLatest { user: UserModel? ->
                            val fbUser = authRepository.getCurrentUser()
                            val activeProfile: UserModel = user ?: if (fbUser != null) {
                                UserModel(
                                    userId = fbUser.uid,
                                    email = fbUser.email ?: "",
                                    displayName = fbUser.displayName ?: "User",
                                    photoUrl = fbUser.photoUrl?.toString(),
                                    dailyCredits = 5
                                )
                            } else {
                                defaultGuestProfile
                            }
                            _userProfile.value = activeProfile
                            _totalEnhancements.value = activeProfile.totalEnhancements
                            _referralCode.value = activeProfile.referralCode
                            _uiState.value = ProfileUiState.Success(activeProfile, isGuest = (activeProfile.userId == "guest_user"))
                            if (activeProfile.referralCode.isEmpty() && activeProfile.userId != "guest_user") {
                                referralRepository.generateReferralCode(effectiveUserId)
                            }
                        }
                } ?: run {
                    if (_uiState.value is ProfileUiState.Loading) {
                        val fbUser = authRepository.getCurrentUser()
                        val fallback: UserModel? = if (fbUser != null) {
                            UserModel(
                                userId = fbUser.uid,
                                email = fbUser.email ?: "",
                                displayName = fbUser.displayName ?: "User",
                                photoUrl = fbUser.photoUrl?.toString(),
                                dailyCredits = 5
                            )
                        } else null

                        if (fallback != null) {
                            _userProfile.value = fallback
                            _uiState.value = ProfileUiState.Success(fallback, isGuest = false)
                        } else {
                            _uiState.value = ProfileUiState.Error("Profile loading timed out. Please check your connection and tap Retry.", canRetry = true)
                        }
                    }
                }
            } catch (e: Exception) {
                if (_uiState.value is ProfileUiState.Loading) {
                    _uiState.value = ProfileUiState.Error(e.localizedMessage ?: "Unable to load profile data", canRetry = true)
                }
            }
        }

        viewModelScope.launch {
            processingHistoryRepository.getStorageUsed(effectiveUserId)
                .catch { /* ignore */ }
                .collectLatest { bytes ->
                    _storageUsedMb.value = bytes / (1024f * 1024f) // Convert bytes to MB
                }
        }

        viewModelScope.launch {
            referralRepository.getReferralCount(effectiveUserId)
                .catch { /* ignore */ }
                .collectLatest { count ->
                    _referralCount.value = count
                }
        }
    }

    fun retry(userId: String) {
        initializedUserId = null
        loadProfile(userId)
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
