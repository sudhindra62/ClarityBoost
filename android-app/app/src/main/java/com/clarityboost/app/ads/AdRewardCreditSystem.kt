package com.clarityboost.app.ads

import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed class EnhancementOption {
    data class UseFreeCredit(val creditsRemaining: Int) : EnhancementOption()
    data class WatchAdForImage(val adReady: Boolean) : EnhancementOption()
    data class WatchAdForVideo(val adReady: Boolean) : EnhancementOption()
    object UsePremium : EnhancementOption()
    object BuyCredits : EnhancementOption()
    object GoPremium : EnhancementOption()
}

@Singleton
class AdRewardCreditSystem @Inject constructor(
    private val firestore: FirebaseFirestore
) {

    suspend fun deductCredit(userId: String): Result<Unit> {
        val userRef = firestore.collection("users").document(userId)
        return try {
            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(userRef)
                if (!snapshot.exists()) {
                    throw Exception("User not found")
                }
                
                val subType = snapshot.getString("subscriptionType") ?: "free"
                if (subType == "premium") {
                    return@runTransaction
                }

                val daily = snapshot.getLong("dailyCredits") ?: 0L
                val adRewarded = snapshot.getLong("adRewardedCredits") ?: 0L
                val bonus = snapshot.getLong("bonusCredits") ?: 0L

                if (daily > 0) {
                    transaction.update(userRef, "dailyCredits", daily - 1)
                } else if (adRewarded > 0) {
                    transaction.update(userRef, "adRewardedCredits", adRewarded - 1)
                } else if (bonus > 0) {
                    transaction.update(userRef, "bonusCredits", bonus - 1)
                } else {
                    throw Exception("Not enough credits to perform this action.")
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addAdRewardCredits(userId: String, amount: Int): Result<Unit> {
        val userRef = firestore.collection("users").document(userId)
        return try {
            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(userRef)
                if (!snapshot.exists()) {
                    throw Exception("User not found")
                }
                val current = snapshot.getLong("adRewardedCredits") ?: 0L
                transaction.update(userRef, "adRewardedCredits", current + amount)
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getEnhancementOptions(user: UserModel?, fileType: String, isImageAdReady: Boolean, isVideoAdReady: Boolean): List<EnhancementOption> {
        if (user == null) return emptyList()
        if (user.subscriptionType == "premium") return listOf(EnhancementOption.UsePremium)

        val options = mutableListOf<EnhancementOption>()
        val totalCredits = user.dailyCredits + user.bonusCredits + user.adRewardedCredits

        if (totalCredits > 0) {
            options.add(EnhancementOption.UseFreeCredit(totalCredits))
        }

        if (fileType == "image" || fileType == "image/jpeg" || fileType == "image/png") {
            options.add(EnhancementOption.WatchAdForImage(isImageAdReady))
        } else {
            options.add(EnhancementOption.WatchAdForVideo(isVideoAdReady))
        }

        options.add(EnhancementOption.GoPremium)
        return options
    }
}
