package com.clarityboost.app.domain.usecase

import android.net.Uri
import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.domain.manager.CreditManager
import com.clarityboost.app.domain.repository.ImageEnhancementRepository
import com.clarityboost.app.utils.NetworkResult
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject

class EnhanceImageUseCase @Inject constructor(
    private val repository: ImageEnhancementRepository,
    private val creditManager: CreditManager
) {
    suspend operator fun invoke(imageUri: Uri): NetworkResult<String> {
        val auth = FirebaseAuth.getInstance()
        val userId = auth.currentUser?.uid
        
        if (userId != null) {
            val totalCreditsBytes = creditManager.getTotalAvailableCredits(userId).firstOrNull() ?: 0
            if (totalCreditsBytes <= 0) {
                return NetworkResult.Error("Not enough credits")
            }
            
            // Deduct credits before enhancing
            creditManager.deductCredit(userId)
        }
        
        return repository.enhanceImage(imageUri)
    }
}
