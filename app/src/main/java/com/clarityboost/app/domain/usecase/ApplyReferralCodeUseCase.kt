package com.clarityboost.app.domain.usecase

import com.clarityboost.app.domain.repository.ReferralRepository
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject

class ApplyReferralCodeUseCase @Inject constructor(
    private val referralRepository: ReferralRepository
) {
    suspend operator fun invoke(userId: String, code: String): Result<Unit> {
        val hasAlreadyUsed = referralRepository.hasAlreadyUsedReferral(userId).firstOrNull() ?: false
        if (hasAlreadyUsed) {
            return Result.failure(Exception("Referral code already applied"))
        }

        return referralRepository.applyReferralCode(userId, code)
    }
}
