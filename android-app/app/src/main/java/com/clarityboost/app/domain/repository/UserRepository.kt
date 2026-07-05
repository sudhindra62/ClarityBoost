package com.clarityboost.app.domain.repository

import com.clarityboost.app.data.model.UserModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    suspend fun createUserProfile(firebaseUser: FirebaseUser): Result<Unit>
    fun getUserProfile(userId: String): Flow<UserModel?>
    suspend fun updateFcmToken(userId: String, token: String): Result<Unit>
    suspend fun deductCredit(userId: String): Result<Unit>
    suspend fun resetDailyCredits(userId: String): Result<Unit>
    suspend fun updateDisplayName(userId: String, name: String): Result<Unit>
    
    // Phase 2
    suspend fun incrementTotalEnhancements(userId: String): Result<Unit>
    suspend fun updateStorageUsed(userId: String, bytes: Long): Result<Unit>
    suspend fun updatePreferredEnhancementType(userId: String, type: String): Result<Unit>
    suspend fun updateLastAppOpen(userId: String): Result<Unit>
    fun getBonusCredits(userId: String): Flow<Int>
    suspend fun addBonusCredits(userId: String, amount: Int): Result<Unit>
}
