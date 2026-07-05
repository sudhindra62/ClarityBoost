package com.clarityboost.app.domain.usecase

import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import javax.inject.Inject

class ToggleFavoriteUseCase @Inject constructor(
    private val processingHistoryRepository: ProcessingHistoryRepository
) {
    suspend operator fun invoke(jobId: String, isFavorited: Boolean): Result<Unit> {
        return processingHistoryRepository.toggleFavorite(jobId, isFavorited)
    }
}
