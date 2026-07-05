package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.ads.AdMonetizationManager
import com.clarityboost.app.ads.RewardType
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.manager.EnhancementGatekeeper
import com.clarityboost.app.domain.manager.VideoLimitChecker
import com.clarityboost.app.domain.model.*
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.utils.FileValidator
import com.clarityboost.app.utils.UploadManager
import com.clarityboost.app.utils.VideoCompressor
import com.clarityboost.app.worker.ImageEnhancementWorker
import com.clarityboost.app.worker.VideoEnhancementWorker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class EnhancementSelectionViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val fileValidator: FileValidator,
    private val videoCompressor: VideoCompressor,
    private val uploadManager: UploadManager,
    private val tfLiteUpscaler: com.clarityboost.app.ai.TfLiteUpscaler,
    private val videoLimitChecker: VideoLimitChecker,
    private val enhancementGatekeeper: EnhancementGatekeeper,
    private val adMonetizationManager: AdMonetizationManager,
    private val creditManager: CreditManager,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val workManager: WorkManager
) : ViewModel() {

    private val _selectedUri = MutableStateFlow<Uri?>(null)
    val selectedUri = _selectedUri.asStateFlow()

    private val _fileInfo = MutableStateFlow<FileInfo?>(null)
    val fileInfo = _fileInfo.asStateFlow()

    private val _selectedEnhancementType = MutableStateFlow<EnhancementType?>(EnhancementType.UPSCALE_4X)
    val selectedEnhancementType = _selectedEnhancementType.asStateFlow()
    
    private val _selectedVideoEnhancementType = MutableStateFlow<VideoEnhancementType?>(VideoEnhancementType.SHARPEN)
    val selectedVideoEnhancementType = _selectedVideoEnhancementType.asStateFlow()

    private val _selectedQuality = MutableStateFlow(Quality.X2)
    val selectedQuality = _selectedQuality.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium = _isPremium.asStateFlow()

    val gatePermission: StateFlow<GatePermission> = auth.currentUser?.uid?.let { uid ->
        enhancementGatekeeper.getPermission(uid).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GatePermission.WatchAdToEnhance(false))
    } ?: MutableStateFlow(GatePermission.WatchAdToEnhance(false))

    val canEnhance = combine(_selectedUri, _selectedEnhancementType) { uri, type ->
        uri != null && type != null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _jobIdStarted = MutableStateFlow<String?>(null)
    val jobIdStarted = _jobIdStarted.asStateFlow()

    fun setFile(uri: Uri, info: FileInfo) {
        _selectedUri.value = uri
        _fileInfo.value = info
    }

    fun setEnhancementType(type: EnhancementType) {
        _selectedEnhancementType.value = type
    }
    
    fun setVideoEnhancementType(type: VideoEnhancementType) {
        _selectedVideoEnhancementType.value = type
    }

    fun setQuality(quality: Quality) {
        _selectedQuality.value = quality
    }

    fun onEnhanceClicked(activity: Activity) {
        val currentPermission = gatePermission.value
        val userId = auth.currentUser?.uid ?: return
        val isVideo = _fileInfo.value?.isVideo ?: false

        when (currentPermission) {
            is GatePermission.PremiumUnlimited,
            is GatePermission.FreePass,
            is GatePermission.HasDailyCredits,
            is GatePermission.HasAdCredits -> {
                viewModelScope.launch {
                    // deduct credit if not free pass or premium
                    if (currentPermission is GatePermission.HasDailyCredits || currentPermission is GatePermission.HasAdCredits) {
                         val result = creditManager.deductCredit(userId)
                         if (result.isSuccess) {
                             startEnhancementJob()
                         } else {
                             // Handle error
                         }
                    } else {
                        startEnhancementJob()
                    }
                }
            }
            is GatePermission.WatchAdToEnhance -> {
                if (currentPermission.adReady) {
                    val rewardType = if (isVideo) RewardType.VIDEO else RewardType.IMAGE
                    adMonetizationManager.showRewardedAd(
                        rewardType, 
                        activity,
                        onRewarded = { _ ->
                            viewModelScope.launch {
                                // Add 2 credits upon watching the ad (or 1 for video, prompt said "+2 image credits, +1 video" but instruction says "on reward add 2 credits")
                                val creditsToAdd = if (isVideo) 1 else 2
                                creditManager.addAdCredits(userId, creditsToAdd)
                                // deduct 1 for the current run
                                creditManager.deductCredit(userId)
                                startEnhancementJob()
                            }
                        },
                        onDismissed = {
                            // ad dismissed
                        }
                    )
                }
            }
        }
    }

    private suspend fun startEnhancementJob() {
        val uri = selectedUri.value ?: return
        val info = fileInfo.value ?: return
        val userId = auth.currentUser?.uid ?: return
        val jobId = UUID.randomUUID().toString()

        val typeName = if (info.isVideo) _selectedVideoEnhancementType.value?.name ?: "UNKNOWN" else _selectedEnhancementType.value?.name ?: "UNKNOWN"

        val jobData = com.clarityboost.app.data.model.ProcessingHistory(
            jobId = jobId,
            userId = userId,
            enhancementType = typeName,
            fileType = if (info.isVideo) "video" else "image",
            originalFileUrl = uri.toString(),
            status = "PROCESSING",
            createdAt = com.google.firebase.Timestamp.now()
        )
        processingHistoryRepository.createJob(jobData)

        val inputData = workDataOf(
            "jobId" to jobId,
            "inputUriString" to uri.toString(),
            "enhancementType" to typeName
        )

        val request = if (info.isVideo) {
            OneTimeWorkRequestBuilder<VideoEnhancementWorker>()
                .setInputData(inputData)
                .addTag("job_$jobId")
                .build()
        } else {
            OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                .setInputData(inputData)
                .addTag("job_$jobId")
                .build()
        }

        workManager.enqueue(request)
        _jobIdStarted.value = jobId
    }

    override fun onCleared() {
        super.onCleared()
        tfLiteUpscaler.release()
    }
}
