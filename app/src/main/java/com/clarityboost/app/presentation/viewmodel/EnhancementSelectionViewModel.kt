package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.ads.AdMonetizationManager
import com.clarityboost.app.ads.RewardType
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.manager.EnhancementGatekeeper
import com.clarityboost.app.domain.model.*
import com.clarityboost.app.domain.usecase.StartEnhancementUseCase
import com.clarityboost.app.worker.ImageEnhancementWorker
import com.clarityboost.app.worker.VideoEnhancementWorker
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class NavigationEvent {
    data class ToProcessingScreen(val jobId: String) : NavigationEvent()
}

@HiltViewModel
class EnhancementSelectionViewModel @Inject constructor(
    private val auth: FirebaseAuth,
    private val gatekeeper: EnhancementGatekeeper,
    private val adMonetizationManager: AdMonetizationManager,
    private val creditManager: CreditManager,
    private val startEnhancementUseCase: StartEnhancementUseCase,
    private val workManager: WorkManager,
    private val workStateRepository: WorkStateRepository,
    
    @ApplicationContext private val context: Context,
    private val deviceCapabilityManager: com.clarityboost.app.data.enhancement.DeviceCapabilityManager,
    private val enhancementSubmissionService: com.clarityboost.app.domain.manager.EnhancementSubmissionService
) : ViewModel() {

    private val isSubmitting = java.util.concurrent.atomic.AtomicBoolean(false)

    private val _selectedUri = MutableStateFlow<Uri?>(null)
    val selectedUri = _selectedUri.asStateFlow()

    private val _fileInfo = MutableStateFlow<FileInfo?>(null)
    val fileInfo = _fileInfo.asStateFlow()

    private val _selectedFileType = MutableStateFlow(FileType.IMAGE)
    val selectedFileType = _selectedFileType.asStateFlow()

    private val _selectedEnhancementType = MutableStateFlow(EnhancementType.UPSCALE_4X)
    val selectedEnhancementType = _selectedEnhancementType.asStateFlow()
    
    private val _selectedVideoType = MutableStateFlow(VideoEnhancementType.AUTO)
    val selectedVideoType = _selectedVideoType.asStateFlow()
    val selectedVideoEnhancementType = _selectedVideoType.asStateFlow()

    private val _selectedQuality = MutableStateFlow(Quality.X2)
    val selectedQuality = _selectedQuality.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium = _isPremium.asStateFlow()

    private val _gatePermission = MutableStateFlow<GatePermission>(GatePermission.WatchAdToEnhance(false))
    val gatePermission = _gatePermission.asStateFlow()

    private val _navigationEvent = MutableStateFlow<NavigationEvent?>(null)
    val navigationEvent = _navigationEvent.asStateFlow()

    private val _jobIdStarted = MutableStateFlow<String?>(null)
    val jobIdStarted = _jobIdStarted.asStateFlow()
    
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    val tierLabel: StateFlow<String> = flow {
        emit(deviceCapabilityManager.getTierLabel())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = "Standard"
    )

    private val userId: String
        get() = auth.currentUser?.uid ?: "guest"

    init {
        viewModelScope.launch {
            auth.currentUser?.uid?.let { uid ->
                gatekeeper.getPermission(uid).collect {
                    _gatePermission.value = it
                }
            }
        }
    }

    val canEnhance = combine(_selectedUri, _selectedEnhancementType) { uri, type ->
        uri != null && type != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun setFile(uri: Uri, info: FileInfo) {
        _selectedUri.value = uri
        _fileInfo.value = info
        _selectedFileType.value = if (info.isVideo) FileType.VIDEO else FileType.IMAGE
    }

    fun setEnhancementType(type: EnhancementType) {
        _selectedEnhancementType.value = type
    }
    
    fun setVideoEnhancementType(type: VideoEnhancementType) {
        _selectedVideoType.value = type
    }

    fun setQuality(quality: Quality) {
        _selectedQuality.value = quality
    }

    fun onEnhanceClicked(activity: Activity) {
        if (!isSubmitting.compareAndSet(false, true)) {
            android.util.Log.w("ClarityBoostAI", "Enhancement submission already in progress; ignoring double-tap")
            return
        }

        // Capture immutable snapshot of request before async callbacks
        val currentUri = _selectedUri.value
        if (currentUri == null) {
            isSubmitting.set(false)
            return
        }
        val currentFileType = _selectedFileType.value
        val currentEnhancementType = _selectedEnhancementType.value
        val currentVideoType = _selectedVideoType.value
        val currentUserId = userId

        viewModelScope.launch {
            try {
                val permission = gatekeeper.getPermission(currentUserId).first()
                val isVideo = currentFileType == FileType.VIDEO

                when (permission) {
                    is GatePermission.PremiumUnlimited -> {
                        executeSubmittedRequest(
                            com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                userId = currentUserId,
                                inputUri = currentUri,
                                fileType = currentFileType,
                                enhancementType = currentEnhancementType,
                                videoEnhancementType = currentVideoType,
                                isPremium = true
                            )
                        )
                    }
                    is GatePermission.HasDailyCredits -> {
                        executeSubmittedRequest(
                            com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                userId = currentUserId,
                                inputUri = currentUri,
                                fileType = currentFileType,
                                enhancementType = currentEnhancementType,
                                videoEnhancementType = currentVideoType,
                                isPremium = false,
                                forceAdCredit = false
                            )
                        )
                    }
                    is GatePermission.HasAdCredits -> {
                        executeSubmittedRequest(
                            com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                userId = currentUserId,
                                inputUri = currentUri,
                                fileType = currentFileType,
                                enhancementType = currentEnhancementType,
                                videoEnhancementType = currentVideoType,
                                isPremium = false,
                                forceAdCredit = true
                            )
                        )
                    }
                    is GatePermission.WatchAdToEnhance -> {
                        if (permission.adReady) {
                            val rewardType = if (isVideo) RewardType.VIDEO else RewardType.IMAGE
                            adMonetizationManager.showRewardedAd(
                                type = rewardType,
                                activity = activity,
                                onRewarded = { _: Int ->
                                    viewModelScope.launch {
                                        val rewardToken = java.util.UUID.randomUUID().toString()
                                        executeSubmittedRequest(
                                            com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                                userId = currentUserId,
                                                inputUri = currentUri,
                                                fileType = currentFileType,
                                                enhancementType = currentEnhancementType,
                                                videoEnhancementType = currentVideoType,
                                                rewardToken = rewardToken
                                            )
                                        )
                                    }
                                },
                                onDismissed = {
                                    isSubmitting.set(false)
                                }
                            )
                        } else {
                            // Ad not ready — wait 3s then grant free pass
                            _gatePermission.value = GatePermission.WatchAdToEnhance(false)
                            delay(3000)
                            executeSubmittedRequest(
                                com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                    userId = currentUserId,
                                    inputUri = currentUri,
                                    fileType = currentFileType,
                                    enhancementType = currentEnhancementType,
                                    videoEnhancementType = currentVideoType,
                                    freePassReason = "ad_unavailable"
                                )
                            )
                        }
                    }
                    is GatePermission.FreePass -> {
                        executeSubmittedRequest(
                            com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                                userId = currentUserId,
                                inputUri = currentUri,
                                fileType = currentFileType,
                                enhancementType = currentEnhancementType,
                                videoEnhancementType = currentVideoType,
                                freePassReason = "freepass_granted"
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: "Failed to start enhancement"
                isSubmitting.set(false)
            }
        }
    }

    private suspend fun executeSubmittedRequest(request: com.clarityboost.app.domain.manager.EnhancementSubmissionRequest) {
        val submitResult = enhancementSubmissionService.submitEnhancement(request)
        submitResult.fold(
            onSuccess = { submission ->
                _navigationEvent.value = NavigationEvent.ToProcessingScreen(submission.jobId)
                _jobIdStarted.value = submission.jobId
                isSubmitting.set(false)
            },
            onFailure = { error ->
                _errorMessage.value = error.message ?: "Failed to start enhancement"
                isSubmitting.set(false)
            }
        )
    }

    fun onNavigationHandled() {
        _navigationEvent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        
    }
}
