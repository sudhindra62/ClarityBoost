package com.clarityboost.app.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.domain.usecase.EnhanceImageUseCase
import com.clarityboost.app.utils.NetworkResult
import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.engagement.RatingPromptManager
import android.app.Activity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EnhanceViewModel @Inject constructor(
    private val enhanceImageUseCase: EnhanceImageUseCase,
    private val ratingPromptManager: RatingPromptManager
) : ViewModel() {

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _enhancementState = MutableStateFlow<NetworkResult<String>?>(null)
    val enhancementState: StateFlow<NetworkResult<String>?> = _enhancementState.asStateFlow()

    fun maybeShowRatingPrompt(activity: Activity) {
        viewModelScope.launch {
            ratingPromptManager.maybeShowRatingPrompt(activity)
        }
    }

    fun setSelectedImage(uri: Uri?) {
        _selectedImageUri.value = uri
        // Reset state when new image is picked
        _enhancementState.value = null
    }

    private val _showOutOfCredits = MutableStateFlow(false)
    val showOutOfCredits: StateFlow<Boolean> = _showOutOfCredits.asStateFlow()

    fun dismissOutOfCredits() {
        _showOutOfCredits.value = false
    }

    fun enhanceImage() {
        val uri = _selectedImageUri.value ?: return
        viewModelScope.launch {
            _enhancementState.value = NetworkResult.Loading()
            try {
                val result = enhanceImageUseCase(uri)
                if (result is NetworkResult.Error && result.message?.contains("Not enough credits") == true) {
                    _showOutOfCredits.value = true
                    _enhancementState.value = null
                } else {
                    _enhancementState.value = result
                }
            } catch (e: Exception) {
                if (e is InsufficientCreditsException || e.message?.contains("Not enough credits") == true) {
                    _showOutOfCredits.value = true
                    _enhancementState.value = null
                } else {
                    _enhancementState.value = NetworkResult.Error(e.message ?: "An error occurred")
                }
            }
        }
    }
}
