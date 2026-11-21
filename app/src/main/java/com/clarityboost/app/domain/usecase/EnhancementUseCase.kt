package com.clarityboost.app.domain.usecase

import android.net.Uri
import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.manager.EnhancementGatekeeper
import com.clarityboost.app.domain.model.EnhancementType
import com.clarityboost.app.domain.model.FileType
import com.clarityboost.app.domain.model.VideoEnhancementType
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.firstOrNull
import java.util.UUID
import javax.inject.Inject

class StartEnhancementUseCase @Inject constructor(
    private val historyRepo: ProcessingHistoryRepository,
    private val creditManager: CreditManager,
    private val gatekeeper: EnhancementGatekeeper
) {
    suspend fun execute(
        userId: String,
        inputUri: Uri,
        fileType: FileType,
        enhancementType: EnhancementType,
        videoEnhancementType: VideoEnhancementType = VideoEnhancementType.AUTO
    ): Result<String> {
        return execute(userId, inputUri, fileType, enhancementType, videoEnhancementType, null, null)
    }

    suspend fun execute(
        userId: String,
        inputUri: Uri,
        fileType: FileType,
        enhancementType: EnhancementType,
        videoEnhancementType: VideoEnhancementType = VideoEnhancementType.AUTO,
        creditsUsed: Int? = null,
        creditBucket: String? = null
    ): Result<String> {
        val effectiveCreditsUsed: Int
        var effectiveBucket: String? = creditBucket
        var newlyDeducted = false

        if (creditsUsed != null) {
            effectiveCreditsUsed = creditsUsed
        } else if (userId.isNotBlank() && userId != "guest" && userId != "guest_user") {
            val deductResult = creditManager.deductCredit(userId)
            if (deductResult.isFailure) {
                return Result.failure(deductResult.exceptionOrNull() ?: InsufficientCreditsException("Failed to deduct credit, please try again."))
            }
            val deduction = deductResult.getOrThrow()
            effectiveCreditsUsed = deduction.creditsDeducted
            effectiveBucket = deduction.bucket
            newlyDeducted = true
        } else {
            effectiveCreditsUsed = 0
        }

        val jobId = UUID.randomUUID().toString()

        return try {
            val job = ProcessingHistory(
                jobId = jobId,
                userId = userId,
                status = "queued",
                fileType = fileType.name,
                enhancementType = if (fileType == FileType.IMAGE) enhancementType.name
                else videoEnhancementType.name,
                isLocalJob = true,
                originalLocalUri = inputUri.toString(),
                createdAt = Timestamp.now(),
                creditsUsed = effectiveCreditsUsed,
                creditBucket = effectiveBucket
            )
            val createResult = historyRepo.createJob(job)
            if (createResult.isFailure) {
                if (effectiveCreditsUsed > 0 && newlyDeducted) {
                    creditManager.rollbackDeduction(userId, jobId, effectiveCreditsUsed, effectiveBucket ?: "dailyCredits")
                }
                return Result.failure(createResult.exceptionOrNull() ?: Exception("Failed to create job"))
            }
            Result.success(jobId)
        } catch (e: Exception) {
            if (effectiveCreditsUsed > 0 && newlyDeducted) {
                creditManager.rollbackDeduction(userId, jobId, effectiveCreditsUsed, effectiveBucket ?: "dailyCredits")
            }
            Result.failure(e)
        }
    }
}
