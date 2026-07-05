package com.clarityboost.app.domain.usecase

import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import javax.inject.Inject

class DeleteJobUseCase @Inject constructor(
    private val processingHistoryRepository: ProcessingHistoryRepository
) {
    suspend operator fun invoke(jobId: String): Result<Unit> {
        return processingHistoryRepository.softDeleteJob(jobId)
    }
}
