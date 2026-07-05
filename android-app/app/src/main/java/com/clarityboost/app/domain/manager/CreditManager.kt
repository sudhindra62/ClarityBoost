package com.clarityboost.app.domain.manager

import com.clarityboost.app.domain.model.CreditBreakdown
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import java.util.Calendar
import java.util.TimeZone

@Singleton
class CreditManager @Inject constructor(
    private val userRepository: UserRepository,
    private val firestore: FirebaseFirestore
) {

    fun getDailyCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { it?.dailyCredits ?: 0 }
    }

    fun getAdCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { (it?.adRewardedCredits ?: 0) + (it?.bonusCredits ?: 0) }
    }

    fun getTotalAvailableCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { profile ->
            profile?.let { it.dailyCredits + it.bonusCredits + it.adRewardedCredits } ?: 0
        }
    }

    fun canEnhance(userId: String): Flow<Boolean> {
        return getTotalAvailableCredits(userId).map { it > 0 }
    }

    suspend fun deductCredit(userId: String): Result<Unit> {
        return try {
            firestore.runTransaction { transaction ->
                val userRef = firestore.collection("users").document(userId)
                val snapshot = transaction.get(userRef)

                if (!snapshot.exists()) {
                    throw Exception("User not found")
                }

                val dailyCredits = snapshot.getLong("dailyCredits") ?: 0
                val bonusCredits = snapshot.getLong("bonusCredits") ?: 0
                val adRewardedCredits = snapshot.getLong("adRewardedCredits") ?: 0

                if (dailyCredits <= 0 && bonusCredits <= 0 && adRewardedCredits <= 0) {
                    throw Exception("Insufficient credits")
                }

                if (dailyCredits > 0) {
                    transaction.update(userRef, "dailyCredits", dailyCredits - 1)
                } else if (adRewardedCredits > 0) {
                    transaction.update(userRef, "adRewardedCredits", adRewardedCredits - 1)
                } else {
                    transaction.update(userRef, "bonusCredits", bonusCredits - 1)
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addAdCredits(userId: String, amount: Int): Result<Unit> {
        return try {
            firestore.collection("users").document(userId)
                .update("adRewardedCredits", com.google.firebase.firestore.FieldValue.increment(amount.toLong())).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getCreditBreakdown(userId: String): Flow<CreditBreakdown> {
        return userRepository.getUserProfile(userId).map { profile ->
            val now = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            val nextReset = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val timeUntilReset = nextReset.timeInMillis - now.timeInMillis

            CreditBreakdown(
                dailyCredits = profile?.dailyCredits ?: 0,
                bonusCredits = profile?.bonusCredits ?: 0,
                adRewardedCredits = profile?.adRewardedCredits ?: 0,
                nextResetTime = timeUntilReset
            )
        }
    }

    suspend fun refundCredit(userId: String): Result<Unit> {
        return try {
            firestore.collection("users").document(userId)
                .update("dailyCredits", com.google.firebase.firestore.FieldValue.increment(1)).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
