package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.usecase.DeleteJobUseCase
import com.clarityboost.app.domain.usecase.GetProcessingHistoryUseCase
import com.clarityboost.app.domain.usecase.ToggleFavoriteUseCase
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class HistoryUiState {
    object Loading : HistoryUiState()
    data class Success(val jobs: List<ProcessingHistory>) : HistoryUiState()
    object Empty : HistoryUiState()
    data class Error(val message: String) : HistoryUiState()
}

sealed class FavoritesUiState {
    object Loading : FavoritesUiState()
    data class Success(val jobs: List<ProcessingHistory>) : FavoritesUiState()
    object Empty : FavoritesUiState()
    data class Error(val message: String) : FavoritesUiState()
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val getProcessingHistoryUseCase: GetProcessingHistoryUseCase,
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase,
    private val deleteJobUseCase: DeleteJobUseCase,
    private val performanceTracker: PerformanceTracker
) : ViewModel() {

    private val _historyState = MutableStateFlow<HistoryUiState>(HistoryUiState.Loading)
    val historyState: StateFlow<HistoryUiState> = _historyState.asStateFlow()

    private val _favoritesState = MutableStateFlow<FavoritesUiState>(FavoritesUiState.Loading)
    val favoritesState: StateFlow<FavoritesUiState> = _favoritesState.asStateFlow()

    private val _filterType = MutableStateFlow<String?>(null)
    val filterType: StateFlow<String?> = _filterType.asStateFlow()

    fun loadHistory(userId: String) {
        val trace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_HISTORY_SCREEN_LOAD)
        var isFirstLoad = true
        
        viewModelScope.launch {
            _historyState.value = HistoryUiState.Loading
            getProcessingHistoryUseCase(userId)
                .catch { e -> 
                    _historyState.value = HistoryUiState.Error(e.message ?: "Unknown error") 
                    if (isFirstLoad) { performanceTracker.stopTrace(trace); isFirstLoad = false }
                }
                .collect { jobs ->
                    if (isFirstLoad) { performanceTracker.stopTrace(trace); isFirstLoad = false }
                    val filtered = _filterType.value?.let { type ->
                        jobs.filter { it.enhancementType == type }
                    } ?: jobs

                    if (filtered.isEmpty()) {
                        _historyState.value = HistoryUiState.Empty
                    } else {
                        _historyState.value = HistoryUiState.Success(filtered)
                    }
                }
        }
    }

    fun loadFavorites(userId: String) {
        viewModelScope.launch {
            _favoritesState.value = FavoritesUiState.Loading
            processingHistoryRepository.getFavoritedJobs(userId)
                .catch { e -> _favoritesState.value = FavoritesUiState.Error(e.message ?: "Unknown error") }
                .collect { jobs ->
                    if (jobs.isEmpty()) {
                        _favoritesState.value = FavoritesUiState.Empty
                    } else {
                        _favoritesState.value = FavoritesUiState.Success(jobs)
                    }
                }
        }
    }

    fun toggleFavorite(jobId: String, isFavorited: Boolean) {
        viewModelScope.launch {
            toggleFavoriteUseCase(jobId, isFavorited)
        }
    }

    fun deleteJob(jobId: String) {
        viewModelScope.launch {
            deleteJobUseCase(jobId)
        }
    }

    fun setFilter(userId: String, type: String?) {
        _filterType.value = type
        loadHistory(userId)
    }
}
