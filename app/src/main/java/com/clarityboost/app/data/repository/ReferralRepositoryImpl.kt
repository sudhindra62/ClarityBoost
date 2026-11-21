package com.clarityboost.app.data.repository

import com.clarityboost.app.data.model.Referral
import com.clarityboost.app.domain.repository.ReferralRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

class ReferralRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : ReferralRepository {

    override suspend fun generateReferralCode(userId: String): Result<String> {
        return try {
            val userRef = firestore.collection("users").document(userId)
            val snapshot = userRef.get().await()
            var code = snapshot.getString("referralCode")
            
            if (code.isNullOrEmpty()) {
                code = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
                // Ensure uniqueness could be tricky without backend, but 6-char hex is reasonably unique.
                userRef.update("referralCode", code).await()
            }
            Result.success(code)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun applyReferralCode(userId: String, code: String): Result<Unit> {
        return try {
            val usersCol = firestore.collection("users")
            val querySnapshot = usersCol.whereEqualTo("referralCode", code).get().await()
            if (querySnapshot.isEmpty) {
                return Result.failure(Exception("Invalid referral code"))
            }
            
            val referrerDoc = querySnapshot.documents.first()
            val referrerId = referrerDoc.id
            if (referrerId == userId) {
                return Result.failure(Exception("Cannot apply your own referral code"))
            }

            val curUserRef = usersCol.document(userId)
            val referrerRef = usersCol.document(referrerId)
            val referralRef = firestore.collection("referrals").document()

            firestore.runTransaction { transaction ->
                val curUserSnapshot = transaction.get(curUserRef)
                
                if (curUserSnapshot.getString("referredBy") != null) {
                    throw Exception("You have already used a referral code.")
                }

                val curBonus = curUserSnapshot.getLong("bonusCredits") ?: 0L
                val refBonus = transaction.get(referrerRef).getLong("bonusCredits") ?: 0L

                // Phase 6 Update: 10 credits for referrer on sign up
                val referrerBonusAmount = 10
                val userBonusAmount = 10 // Let's give user 10 as well
                
                transaction.update(curUserRef, "referredBy", referrerId)
                transaction.update(curUserRef, "bonusCredits", curBonus + userBonusAmount)
                transaction.update(referrerRef, "bonusCredits", refBonus + referrerBonusAmount)

                val referral = Referral(
                    referralId = referralRef.id,
                    referrerId = referrerId,
                    referredUserId = userId,
                    createdAt = Timestamp.now(),
                    bonusAwarded = true
                )
                transaction.set(referralRef, referral)
            }.await()
            
            // Log to analytics
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(com.google.firebase.FirebaseApp.getInstance().applicationContext)
                .logEvent("referral_signup", android.os.Bundle().apply {
                    putString("referrer_id", referrerId)
                    putString("user_id", userId)
                })

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getReferralCount(userId: String): Flow<Int> = callbackFlow {
        val listener = firestore.collection("referrals")
            .whereEqualTo("referrerId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    trySend(snapshot.size())
                } else {
                    trySend(0)
                }
            }
        awaitClose { listener.remove() }
    }

    override fun hasAlreadyUsedReferral(userId: String): Flow<Boolean> = callbackFlow {
        val listener = firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val referredBy = snapshot.getString("referredBy")
                    trySend(!referredBy.isNullOrEmpty())
                } else {
                    trySend(false)
                }
            }
        awaitClose { listener.remove() }
    }
}
