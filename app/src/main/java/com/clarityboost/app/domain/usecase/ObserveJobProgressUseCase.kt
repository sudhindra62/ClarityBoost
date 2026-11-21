package com.clarityboost.app.domain.usecase

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveJobProgressUseCase @Inject constructor(
    private val processingHistoryRepository: ProcessingHistoryRepository
) {
    operator fun invoke(jobId: String): Flow<ProcessingHistory?> {
        return processingHistoryRepository.observeJob(jobId)
    }
}
