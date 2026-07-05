package com.clarityboost.app.notification

import com.clarityboost.app.data.local.AppPreferencesManager
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FcmTokenManagerTest {

    private lateinit var firestore: FirebaseFirestore
    private lateinit var dataStoreManager: AppPreferencesManager
    private lateinit var messaging: FirebaseMessaging
    private lateinit var manager: FcmTokenManager
    private lateinit var collectionRef: CollectionReference
    private lateinit var docRef: DocumentReference

    @Before
    fun setup() {
        firestore = mockk(relaxed = true)
        dataStoreManager = mockk(relaxed = true)
        messaging = mockk(relaxed = true)
        collectionRef = mockk(relaxed = true)
        docRef = mockk(relaxed = true)

        mockkStatic(FirebaseMessaging::class)
        every { FirebaseMessaging.getInstance() } returns messaging

        every { firestore.collection("users") } returns collectionRef
        every { collectionRef.document("test_uid") } returns docRef
        every { docRef.update("fcmToken", any()) } returns Tasks.forResult(null)
        
        manager = FcmTokenManager(firestore, dataStoreManager)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test token saved on first login`() = runTest {
        every { messaging.token } returns Tasks.forResult("new_token")
        coEvery { dataStoreManager.saveFcmToken(any()) } returns Unit
        coEvery { dataStoreManager.saveFcmTokenTimestamp(any()) } returns Unit

        val result = manager.refreshAndSaveToken("test_uid")

        assertTrue(result)
        verify { docRef.update("fcmToken", "new_token") }
        coVerify { dataStoreManager.saveFcmToken("new_token") }
    }

    @Test
    fun `test delete token`() = runTest {
        every { messaging.deleteToken() } returns Tasks.forResult(null)
        val result = manager.deleteToken()
        assertTrue(result)
        verify { messaging.deleteToken() }
    }
}
