package com.clarityboost.app.domain.repository

import kotlinx.coroutines.flow.Flow

interface ReferralRepository {
    suspend fun generateReferralCode(userId: String): Result<String>
    suspend fun applyReferralCode(userId: String, code: String): Result<Unit>
    fun getReferralCount(userId: String): Flow<Int>
    fun hasAlreadyUsedReferral(userId: String): Flow<Boolean>
}
