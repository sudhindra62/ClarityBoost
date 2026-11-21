package com.clarityboost.app.domain.usecase

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetProcessingHistoryUseCase @Inject constructor(
    private val processingHistoryRepository: ProcessingHistoryRepository
) {
    operator fun invoke(userId: String, limit: Long = 50): Flow<List<ProcessingHistory>> {
        return processingHistoryRepository.getJobHistory(userId, limit)
    }
}
