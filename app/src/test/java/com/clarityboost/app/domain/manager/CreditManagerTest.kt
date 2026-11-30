package com.clarityboost.app.domain.manager

import com.clarityboost.app.domain.exception.InsufficientCreditsException
import com.clarityboost.app.domain.repository.UserRepository
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class CreditManagerTest {

    private val userRepository = mock(UserRepository::class.java)
    private val firestore = mock(FirebaseFirestore::class.java)
    private val usersCollection = mock(CollectionReference::class.java)
    private val historyCollection = mock(CollectionReference::class.java)
    private val rollbacksCollection = mock(CollectionReference::class.java)
    private val userDocRef = mock(DocumentReference::class.java)
    private val jobDocRef = mock(DocumentReference::class.java)
    private val rollbackDocRef = mock(DocumentReference::class.java)
    private val userSnapshot = mock(DocumentSnapshot::class.java)
    private val jobSnapshot = mock(DocumentSnapshot::class.java)
    private val rollbackSnapshot = mock(DocumentSnapshot::class.java)
    private val transaction = mock(Transaction::class.java)

    private lateinit var creditManager: CreditManager

    private val testUserId = "test_user_789"
    private val testJobId = "test_job_123"

    @Before
    fun setUp() {
        creditManager = CreditManager(userRepository, firestore)

        `when`(firestore.collection("users")).thenReturn(usersCollection)
        `when`(firestore.collection("processing_history")).thenReturn(historyCollection)
        `when`(firestore.collection("submission_rollbacks")).thenReturn(rollbacksCollection)
        `when`(usersCollection.document(testUserId)).thenReturn(userDocRef)
        `when`(historyCollection.document(testJobId)).thenReturn(jobDocRef)
        `when`(historyCollection.document(org.mockito.kotlin.any())).thenReturn(jobDocRef)
        `when`(rollbacksCollection.document(org.mockito.kotlin.any())).thenReturn(rollbackDocRef)

        `when`(transaction.get(userDocRef)).thenReturn(userSnapshot)
        `when`(transaction.get(jobDocRef)).thenReturn(jobSnapshot)
        `when`(transaction.get(rollbackDocRef)).thenReturn(rollbackSnapshot)

        `when`(jobSnapshot.getString("userId")).thenReturn(testUserId)

        // Default mock transaction execution
        `when`(firestore.runTransaction(any<Transaction.Function<Any>>())).thenAnswer { invocation ->
            val function = invocation.getArgument<Transaction.Function<Any>>(0)
            try {
                val result = function.apply(transaction)
                Tasks.forResult(result)
            } catch (e: Exception) {
                Tasks.forException<Any>(e)
            }
        }
    }

    // 1. Successful debit from dailyCredits
    @Test
    fun deductCredit_whenDailyCreditsAvailable_deductsDailyAndReturnsSuccess() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(3L)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(2L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(0L)

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(1, deduction.creditsDeducted)
        assertEquals("dailyCredits", deduction.bucket)
        verify(transaction).update(userDocRef, "dailyCredits", 2L)
    }

    // 2. Successful debit from adRewardedCredits when dailyCredits == 0
    @Test
    fun deductCredit_whenDailyCreditsZero_deductsAdRewardedCredits() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(4L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(1L)

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(1, deduction.creditsDeducted)
        assertEquals("adRewardedCredits", deduction.bucket)
        verify(transaction).update(userDocRef, "adRewardedCredits", 3L)
    }

    // 3. Successful debit from bonusCredits when daily and ad are 0
    @Test
    fun deductCredit_whenDailyAndAdCreditsZero_deductsBonusCredits() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(0L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(5L)

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(1, deduction.creditsDeducted)
        assertEquals("bonusCredits", deduction.bucket)
        verify(transaction).update(userDocRef, "bonusCredits", 4L)
    }

    // 4. Insufficient credits throws InsufficientCreditsException
    @Test
    fun deductCredit_whenAllCreditsZero_returnsFailureInsufficientCredits() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(0L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(0L)

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is InsufficientCreditsException)
    }

    // 5. Non-existent user document during debit
    @Test
    fun deductCredit_whenUserDocumentDoesNotExist_returnsFailureNoSuchElement() = runTest {
        `when`(userSnapshot.exists()).thenReturn(false)

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoSuchElementException)
    }

    // 6. Premium user deduction returns 0 deducted with bucket "premium"
    @Test
    fun deductCredit_whenUserIsPremium_returnsZeroDeduction() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("premium")

        val result = creditManager.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(0, deduction.creditsDeducted)
        assertEquals("premium", deduction.bucket)
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 7. Guest user deduction returns 0 deducted without querying firestore
    @Test
    fun deductCredit_whenGuestUser_returnsZeroDeductionWithoutFirestore() = runTest {
        val result = creditManager.deductCredit("guest")

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrThrow().creditsDeducted)
        assertEquals("none", result.getOrThrow().bucket)
        verify(firestore, never()).runTransaction(org.mockito.kotlin.any<Transaction.Function<Any>>())
    }

    // 8. Deduct ad credit specifically targets adRewardedCredits
    @Test
    fun deductAdCredit_whenAvailable_deductsFromAdRewardedCredits() = runTest {
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(2L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(1L)

        val result = creditManager.deductAdCredit(testUserId)

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(1, deduction.creditsDeducted)
        assertEquals("adRewardedCredits", deduction.bucket)
        verify(transaction).update(userDocRef, "adRewardedCredits", 1L)
    }

    // 9. Refund credit with missing history document fails
    @Test
    fun refundCredit_whenHistoryDocDoesNotExist_returnsFailureNoSuchElement() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(false)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoSuchElementException)
    }

    // 10. Refund credit with creditsUsed = 0 returns success(false)
    @Test
    fun refundCredit_whenCreditsUsedZero_returnsFalseWithoutMutatingUser() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(0L)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow())
        verify(transaction, never()).update(org.mockito.kotlin.eq(userDocRef), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 11. Refund credit when already refunded returns false (idempotent)
    @Test
    fun refundCredit_whenAlreadyRefunded_returnsFalseWithoutDoubleRefunding() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(true)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow())
        verify(transaction, never()).update(org.mockito.kotlin.eq(userDocRef), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 12. Refund credit when user document missing fails
    @Test
    fun refundCredit_whenUserDocDoesNotExist_returnsFailureNoSuchElement() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("dailyCredits")
        `when`(userSnapshot.exists()).thenReturn(false)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoSuchElementException)
    }

    // 13. Refund credit with creditsUsed > 0 restores into original bucket and marks refunded
    @Test
    fun refundCredit_withAdRewardedBucket_restoresAdRewardedCreditsAtomically() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("adRewardedCredits")

        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(2L)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isSuccess)
        verify(transaction).update(userDocRef, "adRewardedCredits", 3L)
        verify(transaction).update(org.mockito.kotlin.eq(jobDocRef), org.mockito.kotlin.any<Map<String, Any>>())
    }

    // 14. Refund credit with dailyCredits restores dailyCredits
    @Test
    fun refundCredit_withDailyCreditsBucket_restoresDailyCreditsAtomically() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("dailyCredits")

        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(4L)

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow())
        verify(transaction).update(userDocRef, "dailyCredits", 5L)
        verify(transaction).update(org.mockito.kotlin.eq(jobDocRef), org.mockito.kotlin.any<Map<String, Any>>())
    }

    // 15. Rollback deduction requires valid job and returns failure if job record missing
    @Test
    fun rollbackDeduction_whenJobMissing_returnsFailureNoSuchElementException() = runTest {
        `when`(rollbackSnapshot.exists()).thenReturn(false)
        `when`(jobSnapshot.exists()).thenReturn(false)

        val result = creditManager.rollbackDeduction(testUserId, testJobId, 1, "dailyCredits")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is NoSuchElementException)
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    @Test
    fun rollbackDeduction_whenJobValid_restoresCreditAndMarksRolledBack() = runTest {
        `when`(rollbackSnapshot.exists()).thenReturn(false)
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn(testUserId)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("dailyCredits")
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(1L)

        val result = creditManager.rollbackDeduction(testUserId, testJobId, 1, "dailyCredits")

        assertTrue(result.isSuccess)
        verify(transaction).update(userDocRef, "dailyCredits", 2L)
    }

    // 16. Refund credit rejects caller who does not own the job
    @Test
    fun refundCredit_whenCallerDoesNotMatchOwner_returnsFailureSecurityException() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn("victim_user_123")

        val result = creditManager.refundCredit("attacker_user_456", testJobId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 17. Refund credit rejects preferred bucket that differs from recorded bucket
    @Test
    fun refundCredit_whenPreferredBucketMismatched_returnsFailureIllegalArgument() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn(testUserId)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("dailyCredits")

        val result = creditManager.refundCredit(testUserId, testJobId, preferredBucket = "adRewardedCredits")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 18. Refund credit rejects missing or unknown recorded bucket
    @Test
    fun refundCredit_whenRecordedBucketInvalid_returnsFailureIllegalState() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn(testUserId)
        `when`(jobSnapshot.getBoolean("creditRefunded")).thenReturn(false)
        `when`(jobSnapshot.getLong("creditsUsed")).thenReturn(1L)
        `when`(jobSnapshot.getString("creditBucket")).thenReturn("unsupported_bucket")

        val result = creditManager.refundCredit(testUserId, testJobId)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 19. Rollback deduction is durable and idempotent across multiple calls
    @Test
    fun rollbackDeduction_withJobId_idempotentWhenAlreadyRolledBack() = runTest {
        `when`(rollbackSnapshot.exists()).thenReturn(true)
        `when`(rollbackSnapshot.getBoolean("rolledBack")).thenReturn(true)

        val result = creditManager.rollbackDeduction(testUserId, "job_rollback_id", 1, "dailyCredits")

        assertTrue(result.isSuccess)
        // Must NOT touch user balance again since already rolled back
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }

    // 20. Atomic deduction and job creation in one transaction for free user
    @Test
    fun deductAndCreateJobAtomic_freeUserWithDailyCredit_createsJobAndDeductsDaily() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(false) // New job
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("free")
        `when`(userSnapshot.getLong("dailyCredits")).thenReturn(2L)
        `when`(userSnapshot.getLong("adRewardedCredits")).thenReturn(1L)
        `when`(userSnapshot.getLong("bonusCredits")).thenReturn(0L)

        val result = creditManager.deductAndCreateJobAtomic(
            userId = testUserId,
            jobId = testJobId,
            fileUrl = "content://images/test.jpg",
            fileType = "IMAGE",
            enhancementType = "UPSCALE_4X"
        )

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(1, deduction.creditsDeducted)
        assertEquals("dailyCredits", deduction.bucket)

        verify(transaction).update(userDocRef, "dailyCredits", 1L)
        val docCaptor = org.mockito.ArgumentCaptor.forClass(Map::class.java)
        verify(transaction).set(org.mockito.kotlin.eq(jobDocRef), docCaptor.capture())
        val written = docCaptor.value
        assertFalse(written.containsKey("originalFileUrl"))
        assertFalse(written.containsKey("enhancedFileUrl"))
        assertFalse(written.containsKey("localEnhancedPath"))
        assertFalse(written.containsKey("originalLocalUri"))
        assertFalse(written.containsKey("fileSizeBytes"))
        assertFalse(written.values.any { it.toString().contains("content://") })
    }

    // 21. Atomic deduction and job creation for premium user charges 0 credits
    @Test
    fun deductAndCreateJobAtomic_premiumUser_createsJobWithZeroCreditsDeducted() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(false) // New job
        `when`(userSnapshot.exists()).thenReturn(true)
        `when`(userSnapshot.getString("subscriptionType")).thenReturn("premium")

        val result = creditManager.deductAndCreateJobAtomic(
            userId = testUserId,
            jobId = testJobId,
            fileUrl = "content://images/test.jpg",
            fileType = "IMAGE",
            enhancementType = "UPSCALE_4X"
        )

        assertTrue(result.isSuccess)
        val deduction = result.getOrThrow()
        assertEquals(0, deduction.creditsDeducted)
        assertEquals("premium", deduction.bucket)

        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
        verify(transaction).set(org.mockito.kotlin.eq(jobDocRef), org.mockito.kotlin.any<Map<String, Any>>())
    }

    // 22. Idempotent retry rejects foreign user with SecurityException
    @Test
    fun deductAndCreateJobAtomic_existingJobDiffUser_throwsSecurityException() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn("original_owner_user")

        val result = creditManager.deductAndCreateJobAtomic(
            userId = "attacker_user",
            jobId = testJobId,
            fileUrl = "content://images/test.jpg",
            fileType = "IMAGE",
            enhancementType = "UPSCALE_4X"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    // 23. Idempotent retry rejects mismatched parameters with IllegalArgumentException
    @Test
    fun deductAndCreateJobAtomic_existingJobDiffParams_throwsIllegalArgumentException() = runTest {
        `when`(jobSnapshot.exists()).thenReturn(true)
        `when`(jobSnapshot.getString("userId")).thenReturn(testUserId)
        `when`(jobSnapshot.getString("fileType")).thenReturn("IMAGE")
        `when`(jobSnapshot.getString("enhancementType")).thenReturn("UPSCALE_4X")

        val result = creditManager.deductAndCreateJobAtomic(
            userId = testUserId,
            jobId = testJobId,
            fileUrl = "content://images/different_file.jpg",
            fileType = "IMAGE",
            enhancementType = "DENOISE"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    // 24. Unified compensation idempotent when already rolled back
    @Test
    fun compensateOrRefundCredit_whenAlreadyRolledBack_returnsFalseWithoutUpdatingBalance() = runTest {
        `when`(rollbackSnapshot.exists()).thenReturn(true)
        `when`(rollbackSnapshot.getBoolean("rolledBack")).thenReturn(true)

        val result = creditManager.compensateOrRefundCredit(testUserId, testJobId, reason = "test")

        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow())
        verify(transaction, never()).update(org.mockito.kotlin.any<DocumentReference>(), org.mockito.kotlin.any<String>(), org.mockito.kotlin.any())
    }
}
