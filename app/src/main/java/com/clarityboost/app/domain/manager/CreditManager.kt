package com.clarityboost.app.domain.manager

import com.clarityboost.app.domain.exception.InsufficientCreditsException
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

data class CreditDeductionResult(
    val creditsDeducted: Int, // 0 for guest/premium, 1 for paid
    val bucket: String // "dailyCredits", "adRewardedCredits", "bonusCredits", "premium", or "none"
)

@Singleton
class CreditManager @Inject constructor(
    private val userRepository: UserRepository,
    private val firestore: FirebaseFirestore
) {

    fun getDailyCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { it?.dailyCredits ?: 5 }
    }

    fun getAdCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { (it?.adRewardedCredits ?: 0) + (it?.bonusCredits ?: 0) }
    }

    fun getTotalAvailableCredits(userId: String): Flow<Int> {
        return userRepository.getUserProfile(userId).map { profile ->
            profile?.let { it.dailyCredits + it.bonusCredits + it.adRewardedCredits } ?: 5
        }
    }

    fun canEnhance(userId: String): Flow<Boolean> {
        return getTotalAvailableCredits(userId).map { it > 0 }
    }

    suspend fun deductCredit(userId: String): Result<CreditDeductionResult> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user") {
            return Result.success(CreditDeductionResult(creditsDeducted = 0, bucket = "none"))
        }
        return try {
            val result = firestore.runTransaction { transaction ->
                val userRef = firestore.collection("users").document(userId)
                val snapshot = transaction.get(userRef)

                if (!snapshot.exists()) {
                    throw NoSuchElementException("User document does not exist for userId: $userId")
                }

                val subType = snapshot.getString("subscriptionType") ?: "free"
                if (subType.equals("premium", ignoreCase = true)) {
                    return@runTransaction CreditDeductionResult(creditsDeducted = 0, bucket = "premium")
                }

                val dailyCredits = snapshot.getLong("dailyCredits") ?: 0L
                val adRewardedCredits = snapshot.getLong("adRewardedCredits") ?: 0L
                val bonusCredits = snapshot.getLong("bonusCredits") ?: 0L

                if (dailyCredits <= 0L && adRewardedCredits <= 0L && bonusCredits <= 0L) {
                    throw InsufficientCreditsException("Insufficient credits available for enhancement")
                }

                val bucket: String
                if (dailyCredits > 0L) {
                    transaction.update(userRef, "dailyCredits", dailyCredits - 1L)
                    bucket = "dailyCredits"
                } else if (adRewardedCredits > 0L) {
                    transaction.update(userRef, "adRewardedCredits", adRewardedCredits - 1L)
                    bucket = "adRewardedCredits"
                } else {
                    transaction.update(userRef, "bonusCredits", bonusCredits - 1L)
                    bucket = "bonusCredits"
                }

                CreditDeductionResult(creditsDeducted = 1, bucket = bucket)
            }.await()
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deductAdCredit(userId: String): Result<CreditDeductionResult> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user") {
            return Result.success(CreditDeductionResult(creditsDeducted = 0, bucket = "none"))
        }
        return try {
            val result = firestore.runTransaction { transaction ->
                val userRef = firestore.collection("users").document(userId)
                val snapshot = transaction.get(userRef)

                if (!snapshot.exists()) {
                    throw NoSuchElementException("User document does not exist for userId: $userId")
                }

                val subType = snapshot.getString("subscriptionType") ?: "free"
                if (subType.equals("premium", ignoreCase = true)) {
                    return@runTransaction CreditDeductionResult(creditsDeducted = 0, bucket = "premium")
                }

                val adRewardedCredits = snapshot.getLong("adRewardedCredits") ?: 0L
                val bonusCredits = snapshot.getLong("bonusCredits") ?: 0L

                if (adRewardedCredits <= 0L && bonusCredits <= 0L) {
                    throw InsufficientCreditsException("No ad-rewarded credits available")
                }

                val bucket: String
                if (adRewardedCredits > 0L) {
                    transaction.update(userRef, "adRewardedCredits", adRewardedCredits - 1L)
                    bucket = "adRewardedCredits"
                } else {
                    transaction.update(userRef, "bonusCredits", bonusCredits - 1L)
                    bucket = "bonusCredits"
                }

                CreditDeductionResult(creditsDeducted = 1, bucket = bucket)
            }.await()
            Result.success(result)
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

    suspend fun compensateOrRefundCredit(
        userId: String,
        jobId: String,
        preferredBucket: String? = null,
        reason: String? = null
    ): Result<Boolean> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user") {
            return Result.success(false)
        }
        if (jobId.isBlank()) {
            return Result.failure(IllegalArgumentException("jobId is required for credit compensation"))
        }
        return try {
            val compensated = firestore.runTransaction { transaction ->
                val jobRef = firestore.collection("processing_history").document(jobId)
                val jobSnap = transaction.get(jobRef)
                val rollbackRef = firestore.collection("submission_rollbacks").document(jobId)
                val rollbackSnap = transaction.get(rollbackRef)

                // 1. Idempotency checks: If already refunded or rolled back, return false (no-op)
                if (rollbackSnap.exists() && rollbackSnap.getBoolean("rolledBack") == true) {
                    return@runTransaction false
                }
                if (jobSnap.exists() && jobSnap.getBoolean("creditRefunded") == true) {
                    return@runTransaction false
                }

                // 1. History document must exist to prove credit consumption
                if (!jobSnap.exists()) {
                    throw NoSuchElementException("Cannot compensate credit: Processing history job $jobId does not exist to verify debit")
                }

                // 2. Ownership verification: document must belong to caller
                val ownerUserId = jobSnap.getString("userId")
                if (ownerUserId.isNullOrBlank() || ownerUserId != userId) {
                    throw SecurityException("Job $jobId belongs to user '$ownerUserId', not caller '$userId'")
                }

                // 3. Evidence check: must have consumed > 0 credits
                val creditsUsed = jobSnap.getLong("creditsUsed")?.toInt() ?: 0
                if (creditsUsed <= 0) {
                    return@runTransaction false
                }
                val creditsToRestore = creditsUsed

                // 4. Authoritative bucket check: use original stored bucket
                val recordedBucket = jobSnap.getString("creditBucket")
                if (preferredBucket != null && preferredBucket != recordedBucket) {
                    throw IllegalArgumentException("Preferred bucket '$preferredBucket' does not match recorded bucket '$recordedBucket'")
                }
                if (recordedBucket == null || (recordedBucket != "dailyCredits" && recordedBucket != "adRewardedCredits" && recordedBucket != "bonusCredits")) {
                    throw IllegalStateException("Invalid or missing recorded credit bucket '$recordedBucket' for job $jobId")
                }
                val bucket = recordedBucket

                val userRef = firestore.collection("users").document(userId)
                val userSnap = transaction.get(userRef)
                if (!userSnap.exists()) {
                    throw NoSuchElementException("User document does not exist for userId: $userId")
                }

                val targetField = when (bucket) {
                    "adRewardedCredits" -> "adRewardedCredits"
                    "bonusCredits" -> "bonusCredits"
                    else -> "dailyCredits"
                }
                val current = userSnap.getLong(targetField) ?: 0L
                transaction.update(userRef, targetField, current + creditsToRestore)

                if (jobSnap.exists()) {
                    transaction.update(
                        jobRef,
                        mapOf(
                            "creditRefunded" to true,
                            "refundedAt" to com.google.firebase.Timestamp.now(),
                            "refundBucket" to bucket,
                            "refundReason" to (reason ?: "compensation")
                        )
                    )
                }

                transaction.set(
                    rollbackRef,
                    mapOf(
                        "jobId" to jobId,
                        "userId" to userId,
                        "rolledBack" to true,
                        "rolledBackAt" to com.google.firebase.Timestamp.now(),
                        "creditsRestored" to creditsToRestore,
                        "bucket" to bucket,
                        "reason" to (reason ?: "compensation")
                    )
                )
                true
            }.await()
            Result.success(compensated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refundCredit(
        userId: String,
        jobId: String? = null,
        preferredBucket: String? = null
    ): Result<Boolean> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user") {
            return Result.success(false)
        }
        if (jobId.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("jobId is required for verified credit refund"))
        }
        return compensateOrRefundCredit(userId, jobId, preferredBucket, "refund")
    }

    suspend fun rollbackDeduction(
        userId: String,
        jobId: String,
        creditsDeducted: Int = 1,
        bucket: String = "dailyCredits"
    ): Result<Unit> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user" || creditsDeducted <= 0) {
            return Result.success(Unit)
        }
        if (bucket != "dailyCredits" && bucket != "adRewardedCredits" && bucket != "bonusCredits") {
            return Result.failure(IllegalArgumentException("Invalid credit bucket '$bucket' for rollback"))
        }
        val res = compensateOrRefundCredit(userId, jobId, preferredBucket = bucket, reason = "rollback")
        return if (res.isSuccess) Result.success(Unit) else Result.failure(res.exceptionOrNull() ?: Exception("Rollback failed"))
    }

    suspend fun deductAndCreateJobAtomic(
        userId: String,
        jobId: String,
        fileUrl: String,
        fileType: String,
        enhancementType: String,
        fileSizeBytes: Long = 0L,
        isPremiumEntitlement: Boolean = false,
        forceAdCredit: Boolean = false,
        rewardToken: String? = null,
        freePassReason: String? = null
    ): Result<CreditDeductionResult> {
        if (userId.isEmpty() || userId == "guest" || userId == "guest_user") {
            return Result.success(CreditDeductionResult(creditsDeducted = 0, bucket = "none"))
        }
        return try {
            val deduction = firestore.runTransaction { transaction ->
                val jobRef = firestore.collection("processing_history").document(jobId)
                val existingJob = transaction.get(jobRef)
                if (existingJob.exists()) {
                    // Idempotent recovery for interrupted acknowledgement
                    val existingUserId = existingJob.getString("userId")
                    if (existingUserId != null && existingUserId != userId) {
                        throw SecurityException("Job $jobId belongs to user '$existingUserId', not caller '$userId'")
                    }
                    val existingFileUrl = existingJob.getString("originalFileUrl")
                    val existingFileType = existingJob.getString("fileType")
                    val existingEnhancementType = existingJob.getString("enhancementType")
                    if (existingFileUrl != null && existingFileUrl != fileUrl) {
                        throw IllegalArgumentException("Job $jobId parameter mismatch: fileUrl '$fileUrl' != recorded '$existingFileUrl'")
                    }
                    if (existingFileType != null && existingFileType != fileType) {
                        throw IllegalArgumentException("Job $jobId parameter mismatch: fileType '$fileType' != recorded '$existingFileType'")
                    }
                    if (existingEnhancementType != null && existingEnhancementType != enhancementType) {
                        throw IllegalArgumentException("Job $jobId parameter mismatch: enhancementType '$enhancementType' != recorded '$existingEnhancementType'")
                    }
                    val used = existingJob.getLong("creditsUsed")?.toInt() ?: 0
                    val bucket = existingJob.getString("creditBucket") ?: "none"
                    return@runTransaction CreditDeductionResult(used, bucket)
                }

                // Handle zero-cost Rewarded Ad Entitlement
                if (rewardToken != null) {
                    transaction.set(
                        jobRef,
                        mapOf(
                            "jobId" to jobId,
                            "userId" to userId,
                            "originalFileUrl" to fileUrl,
                            "fileType" to fileType,
                            "enhancementType" to enhancementType,
                            "status" to "queued",
                            "fileSizeBytes" to fileSizeBytes,
                            "createdAt" to com.google.firebase.Timestamp.now(),
                            "creditsUsed" to 0,
                            "creditBucket" to "rewarded_ad",
                            "creditRefunded" to false,
                            "isLocalJob" to true,
                            "rewardToken" to rewardToken
                        )
                    )
                    val grantRef = firestore.collection("entitlement_grants").document(jobId)
                    transaction.set(
                        grantRef,
                        mapOf(
                            "jobId" to jobId,
                            "userId" to userId,
                            "type" to "rewarded_ad",
                            "rewardToken" to rewardToken,
                            "grantedAt" to com.google.firebase.Timestamp.now()
                        )
                    )
                    return@runTransaction CreditDeductionResult(creditsDeducted = 0, bucket = "rewarded_ad")
                }

                // Handle zero-cost Free Pass Entitlement
                if (freePassReason != null) {
                    transaction.set(
                        jobRef,
                        mapOf(
                            "jobId" to jobId,
                            "userId" to userId,
                            "originalFileUrl" to fileUrl,
                            "fileType" to fileType,
                            "enhancementType" to enhancementType,
                            "status" to "queued",
                            "fileSizeBytes" to fileSizeBytes,
                            "createdAt" to com.google.firebase.Timestamp.now(),
                            "creditsUsed" to 0,
                            "creditBucket" to "freepass",
                            "creditRefunded" to false,
                            "isLocalJob" to true,
                            "freePassReason" to freePassReason
                        )
                    )
                    val grantRef = firestore.collection("entitlement_grants").document(jobId)
                    transaction.set(
                        grantRef,
                        mapOf(
                            "jobId" to jobId,
                            "userId" to userId,
                            "type" to "freepass",
                            "reason" to freePassReason,
                            "grantedAt" to com.google.firebase.Timestamp.now()
                        )
                    )
                    return@runTransaction CreditDeductionResult(creditsDeducted = 0, bucket = "freepass")
                }

                val userRef = firestore.collection("users").document(userId)
                val userSnap = transaction.get(userRef)
                if (!userSnap.exists()) {
                    throw NoSuchElementException("User document does not exist for userId: $userId")
                }

                val subType = userSnap.getString("subscriptionType") ?: "free"
                val isPremium = isPremiumEntitlement || subType.equals("premium", ignoreCase = true)
                if (isPremium) {
                    transaction.set(
                        jobRef,
                        mapOf(
                            "jobId" to jobId,
                            "userId" to userId,
                            "originalFileUrl" to fileUrl,
                            "fileType" to fileType,
                            "enhancementType" to enhancementType,
                            "status" to "queued",
                            "fileSizeBytes" to fileSizeBytes,
                            "createdAt" to com.google.firebase.Timestamp.now(),
                            "creditsUsed" to 0,
                            "creditBucket" to "premium",
                            "creditRefunded" to false,
                            "isLocalJob" to true
                        )
                    )
                    return@runTransaction CreditDeductionResult(creditsDeducted = 0, bucket = "premium")
                }

                val daily = userSnap.getLong("dailyCredits") ?: 0L
                val adRewarded = userSnap.getLong("adRewardedCredits") ?: 0L
                val bonus = userSnap.getLong("bonusCredits") ?: 0L

                val bucket: String
                if (forceAdCredit) {
                    if (adRewarded <= 0L && bonus <= 0L) {
                        throw InsufficientCreditsException("No ad-rewarded credits available")
                    }
                    if (adRewarded > 0L) {
                        transaction.update(userRef, "adRewardedCredits", adRewarded - 1L)
                        bucket = "adRewardedCredits"
                    } else {
                        transaction.update(userRef, "bonusCredits", bonus - 1L)
                        bucket = "bonusCredits"
                    }
                } else {
                    if (daily <= 0L && adRewarded <= 0L && bonus <= 0L) {
                        throw InsufficientCreditsException("Insufficient credits available for enhancement")
                    }
                    if (daily > 0L) {
                        transaction.update(userRef, "dailyCredits", daily - 1L)
                        bucket = "dailyCredits"
                    } else if (adRewarded > 0L) {
                        transaction.update(userRef, "adRewardedCredits", adRewarded - 1L)
                        bucket = "adRewardedCredits"
                    } else {
                        transaction.update(userRef, "bonusCredits", bonus - 1L)
                        bucket = "bonusCredits"
                    }
                }

                transaction.set(
                    jobRef,
                    mapOf(
                        "jobId" to jobId,
                        "userId" to userId,
                        "originalFileUrl" to fileUrl,
                        "fileType" to fileType,
                        "enhancementType" to enhancementType,
                        "status" to "queued",
                        "fileSizeBytes" to fileSizeBytes,
                        "createdAt" to com.google.firebase.Timestamp.now(),
                        "creditsUsed" to 1,
                        "creditBucket" to bucket,
                        "creditRefunded" to false,
                        "isLocalJob" to true
                    )
                )

                CreditDeductionResult(creditsDeducted = 1, bucket = bucket)
            }.await()
            Result.success(deduction)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
