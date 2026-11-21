package com.clarityboost.app.ads

import com.clarityboost.app.data.model.UserModel
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class AdRewardCreditSystemTest {

    private val firestore = mock(FirebaseFirestore::class.java)
    private val collectionRef = mock(CollectionReference::class.java)
    private val docRef = mock(DocumentReference::class.java)
    private val snapshot = mock(DocumentSnapshot::class.java)
    private val transaction = mock(Transaction::class.java)

    private lateinit var creditSystem: AdRewardCreditSystem

    private val testUserId = "user_ad_credit_123"

    @Before
    fun setUp() {
        creditSystem = AdRewardCreditSystem(firestore)

        `when`(firestore.collection("users")).thenReturn(collectionRef)
        `when`(collectionRef.document(testUserId)).thenReturn(docRef)
        `when`(transaction.get(docRef)).thenReturn(snapshot)
        `when`(snapshot.exists()).thenReturn(true)
        `when`(snapshot.getString("subscriptionType")).thenReturn("free")

        // Intercept runTransaction and execute with mocked Transaction
        `when`(firestore.runTransaction(org.mockito.ArgumentMatchers.any<Transaction.Function<Unit>>())).thenAnswer { invocation ->
            val function = invocation.getArgument<Transaction.Function<Unit>>(0)
            try {
                function.apply(transaction)
                Tasks.forResult<Unit>(Unit)
            } catch (e: Exception) {
                Tasks.forException<Unit>(e)
            }
        }
    }

    // --- getEnhancementOptions Tests ---

    @Test
    fun getEnhancementOptions_nullUser_returnsEmptyList() {
        val options = creditSystem.getEnhancementOptions(null, "image/jpeg", isImageAdReady = true, isVideoAdReady = true)
        assertTrue(options.isEmpty())
    }

    @Test
    fun getEnhancementOptions_premiumUser_returnsOnlyUsePremium() {
        val user = UserModel(subscriptionType = "premium")
        val options = creditSystem.getEnhancementOptions(user, "image/jpeg", isImageAdReady = true, isVideoAdReady = true)

        assertEquals(1, options.size)
        assertTrue(options[0] is EnhancementOption.UsePremium)
    }

    @Test
    fun getEnhancementOptions_freeUser_withCredits_forImage_returnsFreeCreditAndWatchAdImageAndGoPremium() {
        val user = UserModel(subscriptionType = "free", dailyCredits = 2, bonusCredits = 1, adRewardedCredits = 1)
        val options = creditSystem.getEnhancementOptions(user, "image/jpeg", isImageAdReady = true, isVideoAdReady = false)

        assertEquals(3, options.size)
        assertTrue(options[0] is EnhancementOption.UseFreeCredit)
        assertEquals(4, (options[0] as EnhancementOption.UseFreeCredit).creditsRemaining)
        assertTrue(options[1] is EnhancementOption.WatchAdForImage)
        assertTrue((options[1] as EnhancementOption.WatchAdForImage).adReady)
        assertTrue(options[2] is EnhancementOption.GoPremium)
    }

    @Test
    fun getEnhancementOptions_freeUser_withoutCredits_forImage_returnsWatchAdImageAndGoPremium() {
        val user = UserModel(subscriptionType = "free", dailyCredits = 0, bonusCredits = 0, adRewardedCredits = 0)
        val options = creditSystem.getEnhancementOptions(user, "image/png", isImageAdReady = false, isVideoAdReady = false)

        assertEquals(2, options.size)
        assertTrue(options[0] is EnhancementOption.WatchAdForImage)
        assertFalse((options[0] as EnhancementOption.WatchAdForImage).adReady)
        assertTrue(options[1] is EnhancementOption.GoPremium)
    }

    @Test
    fun getEnhancementOptions_freeUser_withCredits_forVideo_returnsFreeCreditAndWatchAdVideo() {
        val user = UserModel(subscriptionType = "free", dailyCredits = 3, bonusCredits = 0, adRewardedCredits = 0)
        val options = creditSystem.getEnhancementOptions(user, "video/mp4", isImageAdReady = false, isVideoAdReady = true)

        assertEquals(3, options.size)
        assertTrue(options[0] is EnhancementOption.UseFreeCredit)
        assertEquals(3, (options[0] as EnhancementOption.UseFreeCredit).creditsRemaining)
        assertTrue(options[1] is EnhancementOption.WatchAdForVideo)
        assertTrue((options[1] as EnhancementOption.WatchAdForVideo).adReady)
        assertTrue(options[2] is EnhancementOption.GoPremium)
    }

    // --- deductCredit Priority Order Tests ---

    @Test
    fun deductCredit_whenDailyCreditsAvailable_deductsDailyCreditsFirst(): Unit = runBlocking {
        // Daily: 3, Ad: 2, Bonus: 1 -> Daily should be decremented to 2
        `when`(snapshot.getLong("dailyCredits")).thenReturn(3L)
        `when`(snapshot.getLong("adRewardedCredits")).thenReturn(2L)
        `when`(snapshot.getLong("bonusCredits")).thenReturn(1L)

        val result = creditSystem.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        verify(transaction).update(docRef, "dailyCredits", 2L)
    }

    @Test
    fun deductCredit_whenDailyCreditsZero_deductsAdRewardedCredits(): Unit = runBlocking {
        // Daily: 0, Ad: 2, Bonus: 1 -> Ad should be decremented to 1
        `when`(snapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(snapshot.getLong("adRewardedCredits")).thenReturn(2L)
        `when`(snapshot.getLong("bonusCredits")).thenReturn(1L)

        val result = creditSystem.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        verify(transaction).update(docRef, "adRewardedCredits", 1L)
    }

    @Test
    fun deductCredit_whenDailyAndAdCreditsZero_deductsBonusCredits(): Unit = runBlocking {
        // Daily: 0, Ad: 0, Bonus: 5 -> Bonus should be decremented to 4
        `when`(snapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(snapshot.getLong("adRewardedCredits")).thenReturn(0L)
        `when`(snapshot.getLong("bonusCredits")).thenReturn(5L)

        val result = creditSystem.deductCredit(testUserId)

        assertTrue(result.isSuccess)
        verify(transaction).update(docRef, "bonusCredits", 4L)
    }

    @Test
    fun deductCredit_whenNoCreditsAvailable_returnsFailure(): Unit = runBlocking {
        `when`(snapshot.getLong("dailyCredits")).thenReturn(0L)
        `when`(snapshot.getLong("adRewardedCredits")).thenReturn(0L)
        `when`(snapshot.getLong("bonusCredits")).thenReturn(0L)

        val result = creditSystem.deductCredit(testUserId)

        assertTrue(result.isFailure)
        assertEquals("Not enough credits to perform this action.", result.exceptionOrNull()?.message)
    }

    // --- addAdRewardCredits Tests ---

    @Test
    fun addAdRewardCredits_incrementsAdRewardedCreditsByGivenAmount(): Unit = runBlocking {
        `when`(snapshot.getLong("adRewardedCredits")).thenReturn(3L)

        val result = creditSystem.addAdRewardCredits(testUserId, 2)

        assertTrue(result.isSuccess)
        verify(transaction).update(docRef, "adRewardedCredits", 5L)
    }
}
