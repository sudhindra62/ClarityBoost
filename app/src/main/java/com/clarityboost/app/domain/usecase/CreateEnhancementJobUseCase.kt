package com.clarityboost.app.domain.usecase

import com.clarityboost.app.data.model.ProcessingHistory
import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.AppConfigRepository
import com.clarityboost.app.domain.repository.ProcessingHistoryRepository
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject

class CreateEnhancementJobUseCase @Inject constructor(
    private val processingHistoryRepository: ProcessingHistoryRepository,
    private val userRepository: UserRepository,
    private val appConfigRepository: AppConfigRepository,
    private val creditManager: CreditManager
) {
    suspend operator fun invoke(
        userId: String,
        fileUrl: String,
        fileSizeBytes: Long,
        fileType: String,
        enhancementType: String,
        isPremium: Boolean
    ): Result<String> {
        return try {
            val config = appConfigRepository.getAppConfig().firstOrNull()
                ?: throw Exception("App config not loaded")
            
            val maxSizeBytes = if (isPremium) {
                config.maxFileSizeMbPremium * 1024L * 1024L
            } else {
                config.maxFileSizeMbFree * 1024L * 1024L
            }
            
            if (fileSizeBytes > maxSizeBytes) {
                return Result.failure(Exception("File size exceeds maximum allowed limit."))
            }
            
            val user = userRepository.getUserProfile(userId).firstOrNull()
                ?: throw Exception("User not found")
                
            val totalCreditsAvailable = user.dailyCredits + user.bonusCredits + user.adRewardedCredits
            if (totalCreditsAvailable <= 0) {
                return Result.failure(InsufficientCreditsException())
            }
            
            val deductResult = creditManager.deductCredit(userId)
            if (deductResult.isFailure) {
                return Result.failure(deductResult.exceptionOrNull() ?: InsufficientCreditsException("Failed to deduct credit, please try again."))
            }
            val deduction = deductResult.getOrThrow()
            val creditsUsed = deduction.creditsDeducted
            val bucket = deduction.bucket

            val job = ProcessingHistory(
                userId = userId,
                originalFileUrl = fileUrl,
                fileType = fileType,
                enhancementType = enhancementType,
                status = "queued",
                fileSizeBytes = fileSizeBytes,
                createdAt = Timestamp.now(),
                creditsUsed = creditsUsed,
                creditBucket = bucket
            )

            val createResult = processingHistoryRepository.createJob(job)
            if (createResult.isFailure) {
                if (creditsUsed > 0) {
                    creditManager.rollbackDeduction(userId, job.jobId, creditsUsed, bucket)
                }
                return createResult
            }
            createResult
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
