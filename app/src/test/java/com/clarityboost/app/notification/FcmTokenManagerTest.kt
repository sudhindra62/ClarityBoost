package com.clarityboost.app.notification

import com.clarityboost.app.data.local.AppPreferencesManager
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.util.concurrent.TimeUnit

class FcmTokenManagerTest {

    private val firestore = mock(FirebaseFirestore::class.java)
    private val dataStoreManager = mock(AppPreferencesManager::class.java)
    private val collectionRef = mock(CollectionReference::class.java)
    private val docRef = mock(DocumentReference::class.java)
    private val firebaseMessaging = mock(FirebaseMessaging::class.java)

    private lateinit var fcmTokenManager: FcmTokenManager

    private val testUserId = "user_fcm_test_456"
    private val testToken = "sample_fcm_registration_token_xyz"

    @Before
    fun setUp() {
        `when`(firestore.collection("users")).thenReturn(collectionRef)
        `when`(collectionRef.document(testUserId)).thenReturn(docRef)
        `when`(docRef.update(org.mockito.ArgumentMatchers.anyMap<String, Any>())).thenReturn(Tasks.forResult(null))

        `when`(firebaseMessaging.token).thenReturn(Tasks.forResult(testToken))
        `when`(firebaseMessaging.deleteToken()).thenReturn(Tasks.forResult(null))

        // Inject the mocked firebaseMessaging via internal override
        fcmTokenManager = FcmTokenManager(firestore, dataStoreManager).apply {
            firebaseMessagingOverride = firebaseMessaging
        }
    }

    @Test
    fun getFcmToken_returnsTokenSuccessfully(): Unit = runBlocking {
        val token = fcmTokenManager.getFcmToken()
        assertNotNull(token)
        assertTrue(token == testToken)
    }

    @Test
    fun refreshAndSaveToken_updatesFirestoreWithArrayUnionAndSavesToDataStore(): Unit = runBlocking {
        val success = fcmTokenManager.refreshAndSaveToken(testUserId)

        assertTrue("refreshAndSaveToken should succeed", success)

        // Verify Firestore update called with fcmToken and arrayUnion
        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updateMap = captor.value
        assertTrue("Map should contain fcmToken", updateMap.containsKey("fcmToken"))
        assertTrue("fcmToken should match", updateMap["fcmToken"] == testToken)
        assertTrue("Map should contain fcmTokens for arrayUnion", updateMap.containsKey("fcmTokens"))

        // Verify DataStore save operations
        verify(dataStoreManager).saveFcmToken(testToken)
        verify(dataStoreManager).saveFcmTokenTimestamp(org.mockito.ArgumentMatchers.anyLong())
    }

    @Test
    fun checkAndRefreshIfStale_whenOlderThanSevenDays_triggersRefresh(): Unit = runBlocking {
        // Timestamp 8 days ago
        val eightDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(8)
        `when`(dataStoreManager.getFcmTokenTimestamp()).thenReturn(flowOf(eightDaysAgo))

        fcmTokenManager.checkAndRefreshIfStale(testUserId)

        // Should trigger update
        verify(docRef).update(org.mockito.ArgumentMatchers.anyMap<String, Any>())
        verify(dataStoreManager).saveFcmToken(testToken)
    }

    @Test
    fun checkAndRefreshIfStale_whenRecent_doesNotTriggerRefresh(): Unit = runBlocking {
        // Timestamp 2 days ago
        val twoDaysAgo = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)
        `when`(dataStoreManager.getFcmTokenTimestamp()).thenReturn(flowOf(twoDaysAgo))

        fcmTokenManager.checkAndRefreshIfStale(testUserId)

        // Should NOT trigger update
        org.mockito.Mockito.verify(docRef, org.mockito.Mockito.never()).update(org.mockito.ArgumentMatchers.anyMap<String, Any>())
    }

    @Test
    fun deleteToken_onLogout_removesTokenFromFirestoreAndClearsDataStore(): Unit = runBlocking {
        `when`(dataStoreManager.getFcmToken()).thenReturn(flowOf(testToken))

        val result = fcmTokenManager.deleteToken(testUserId)

        assertTrue("deleteToken should succeed", result)

        // Verify Firestore arrayRemove was called
        val captor = ArgumentCaptor.forClass(Map::class.java) as ArgumentCaptor<Map<String, Any>>
        verify(docRef).update(captor.capture())

        val updateMap = captor.value
        assertTrue("Map should contain fcmTokens for arrayRemove", updateMap.containsKey("fcmTokens"))

        // Verify FirebaseMessaging deleteToken called
        verify(firebaseMessaging).deleteToken()

        // Verify DataStore cleared
        verify(dataStoreManager).clearFcmToken()
    }
}
