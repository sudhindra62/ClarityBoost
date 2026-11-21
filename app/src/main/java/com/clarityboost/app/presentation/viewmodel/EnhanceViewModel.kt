package com.clarityboost.app.presentation.viewmodel

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.clarityboost.app.data.WorkStateRepository
import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.FileType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.usecase.EnhanceImageUseCase
import com.clarityboost.app.domain.usecase.StartEnhancementUseCase
import com.clarityboost.app.engagement.RatingPromptManager
import com.clarityboost.app.utils.NetworkResult
import com.clarityboost.app.worker.ImageEnhancementWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class EnhanceViewModel @Inject constructor(
    private val enhanceImageUseCase: EnhanceImageUseCase,
    private val ratingPromptManager: RatingPromptManager,
    private val startEnhancementUseCase: StartEnhancementUseCase,
    private val workManager: WorkManager,
    private val workStateRepository: WorkStateRepository,
    private val enhancementSubmissionService: com.clarityboost.app.domain.manager.EnhancementSubmissionService,
    private val processingHistoryRepository: ProcessingHistoryRepository? = null,
    private val creditManager: com.clarityboost.app.domain.manager.CreditManager? = null
) : ViewModel() {

    internal var ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO

    constructor(
        enhanceImageUseCase: EnhanceImageUseCase,
        ratingPromptManager: RatingPromptManager,
        startEnhancementUseCase: StartEnhancementUseCase,
        workManager: WorkManager,
        workStateRepository: WorkStateRepository,
        enhancementSubmissionService: com.clarityboost.app.domain.manager.EnhancementSubmissionService,
        processingHistoryRepository: ProcessingHistoryRepository? = null,
        creditManager: com.clarityboost.app.domain.manager.CreditManager? = null,
        ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
    ) : this(
        enhanceImageUseCase = enhanceImageUseCase,
        ratingPromptManager = ratingPromptManager,
        startEnhancementUseCase = startEnhancementUseCase,
        workManager = workManager,
        workStateRepository = workStateRepository,
        enhancementSubmissionService = enhancementSubmissionService,
        processingHistoryRepository = processingHistoryRepository,
        creditManager = creditManager
    ) {
        this.ioDispatcher = ioDispatcher
    }

    private val isSubmitting = java.util.concurrent.atomic.AtomicBoolean(false)

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _enhancementState = MutableStateFlow<NetworkResult<String>?>(null)
    val enhancementState: StateFlow<NetworkResult<String>?> = _enhancementState.asStateFlow()

    private val _processingJobId = MutableStateFlow<String?>(null)
    val processingJobId: StateFlow<String?> = _processingJobId.asStateFlow()

    private val _showOutOfCredits = MutableStateFlow(false)
    val showOutOfCredits: StateFlow<Boolean> = _showOutOfCredits.asStateFlow()

    private val _selectedType = MutableStateFlow(EnhancementType.AUTO)
    val selectedType: StateFlow<EnhancementType> = _selectedType.asStateFlow()

    private var workObserverJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                val workInfos = withContext(ioDispatcher) {
                    try {
                        workManager.getWorkInfosByTag("clarityboost_inference").get()
                    } catch (_: Throwable) {
                        null
                    }
                }
                // Prefer RUNNING work over ENQUEUED/BLOCKED
                val activeWork = workInfos?.filter { !it.state.isFinished }
                    ?.maxByOrNull { if (it.state == WorkInfo.State.RUNNING) 2 else 1 }
                if (activeWork != null) {
                    _enhancementState.value = NetworkResult.Loading()
                    val restoredJobId = activeWork.tags.firstOrNull { it.startsWith("enhancement_") }?.removePrefix("enhancement_")
                    if (!restoredJobId.isNullOrBlank()) {
                        _processingJobId.value = restoredJobId
                    }
                    observeWorkState(activeWork.id)
                }
            } catch (_: Throwable) {}
        }
    }

    fun maybeShowRatingPrompt(activity: Activity) {
        viewModelScope.launch {
            ratingPromptManager.maybeShowRatingPrompt(activity)
        }
    }

    fun setSelectedImage(uri: Uri?) {
        _selectedImageUri.value = uri
        // Do not clear loading state if an enhancement is currently in progress
        if (_enhancementState.value !is NetworkResult.Loading) {
            _enhancementState.value = null
        }
    }

    fun dismissOutOfCredits() {
        _showOutOfCredits.value = false
    }

    fun setSelectedType(type: EnhancementType) {
        _selectedType.value = type
    }

    fun enhanceImage() {
        val uri = _selectedImageUri.value ?: return
        if (_enhancementState.value is NetworkResult.Loading) {
            android.util.Log.w("ClarityBoostAI", "Enhancement already running; ignoring duplicate call")
            return
        }
        startProductionEnhancement(_selectedType.value)
    }

    fun startProductionEnhancement(type: EnhancementType = _selectedType.value) {
        val uri = _selectedImageUri.value ?: return
        if (!isSubmitting.compareAndSet(false, true) || _enhancementState.value is NetworkResult.Loading) {
            android.util.Log.w("ClarityBoostAI", "Enhancement already in progress; ignoring duplicate tap")
            return
        }

        val targetType = type
        _enhancementState.value = NetworkResult.Loading()

        viewModelScope.launch {
            val userId = try {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
            } catch (_: Throwable) {
                null
            } ?: "guest"

            val request = com.clarityboost.app.domain.manager.EnhancementSubmissionRequest(
                userId = userId,
                inputUri = uri,
                fileType = FileType.IMAGE,
                enhancementType = targetType
            )
            val submitResult = enhancementSubmissionService.submitEnhancement(request)
            submitResult.fold(
                onSuccess = { submission ->
                    _processingJobId.value = submission.jobId
                    observeWorkState(submission.workId, submission.jobId)
                },
                onFailure = { error ->
                    isSubmitting.set(false)
                    if (error is InsufficientCreditsException || error.message?.contains("Not enough credits", ignoreCase = true) == true) {
                        _showOutOfCredits.value = true
                        _enhancementState.value = null
                    } else {
                        _enhancementState.value = NetworkResult.Error(error.message ?: "Failed to start enhancement")
                    }
                }
            )
        }
    }

    internal fun observeWorkState(workId: UUID, fallbackJobId: String? = null) {
        workObserverJob?.cancel()
        val flow = try {
            workManager.getWorkInfoByIdFlow(workId)
        } catch (e: Throwable) {
            isSubmitting.set(false)
            _enhancementState.value = NetworkResult.Error("Failed to observe work progress: ${e.message}")
            return
        }

        workObserverJob = viewModelScope.launch {
            try {
                var nullCount = 0
                flow.collect { workInfo ->
                    if (workInfo != null) {
                        nullCount = 0
                        when (workInfo.state) {
                            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.RUNNING -> {
                                if (_enhancementState.value !is NetworkResult.Loading) {
                                    _enhancementState.value = NetworkResult.Loading()
                                }
                            }
                            WorkInfo.State.SUCCEEDED -> {
                                isSubmitting.set(false)
                                val jobId = workInfo.outputData.getString("jobId")
                                    ?: workInfo.tags.firstOrNull { it.startsWith("enhancement_") }?.removePrefix("enhancement_")
                                    ?: fallbackJobId
                                    ?: ""
                                _enhancementState.value = NetworkResult.Success(jobId)
                                coroutineContext[Job]?.cancel()
                            }
                            WorkInfo.State.FAILED -> {
                                isSubmitting.set(false)
                                val error = workInfo.outputData.getString("error") ?: "Enhancement failed"
                                _enhancementState.value = NetworkResult.Error(error)
                                coroutineContext[Job]?.cancel()
                            }
                            WorkInfo.State.CANCELLED -> {
                                isSubmitting.set(false)
                                _enhancementState.value = null
                                coroutineContext[Job]?.cancel()
                            }
                        }
                    } else {
                        nullCount++
                        if (nullCount >= 5) {
                            // Query WorkManager directly to recover terminal state if flow emitted null repeatedly
                            val directInfo = withContext(ioDispatcher) {
                                try { workManager.getWorkInfoById(workId).get() } catch (_: Throwable) { null }
                            }
                            if (directInfo != null && directInfo.state.isFinished) {
                                isSubmitting.set(false)
                                if (directInfo.state == WorkInfo.State.SUCCEEDED) {
                                    val jobId = directInfo.outputData.getString("jobId") ?: fallbackJobId ?: ""
                                    _enhancementState.value = NetworkResult.Success(jobId)
                                } else {
                                    val error = directInfo.outputData.getString("error") ?: "Enhancement failed"
                                    _enhancementState.value = NetworkResult.Error(error)
                                }
                                coroutineContext[Job]?.cancel()
                            }
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Legitimate cancellation from observer cancellation or ViewModel clearing
                isSubmitting.set(false)
                throw e
            } catch (e: Throwable) {
                isSubmitting.set(false)
                _enhancementState.value = NetworkResult.Error(e.message ?: "Enhancement observation interrupted")
            }
        }
    }

    fun onProcessingNavigationHandled() {
        _processingJobId.value = null
    }
}
