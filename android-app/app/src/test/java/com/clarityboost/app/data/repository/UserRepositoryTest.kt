package com.clarityboost.app.data.repository

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.Exception

@OptIn(ExperimentalCoroutinesApi::class)
class UserRepositoryTest {

    private lateinit var userRepository: UserRepositoryImpl
    private lateinit var firestore: FirebaseFirestore
    private lateinit var remoteConfigManager: com.clarityboost.app.remoteconfig.RemoteConfigManager
    private lateinit var usersCollection: CollectionReference
    private lateinit var userDoc: DocumentReference

    @Before
    fun setup() {
        firestore = mockk(relaxed = true)
        usersCollection = mockk(relaxed = true)
        userDoc = mockk(relaxed = true)
        remoteConfigManager = mockk(relaxed = true)

        every { firestore.collection("users") } returns usersCollection

        userRepository = UserRepositoryImpl(firestore, remoteConfigManager)
        mockkStatic(Tasks::class)
    }

    @Test
    fun `test profile creation`() = runTest {
        val uid = "user_123"
        val email = "test@example.com"
        val displayName = "Test User"
        
        val firebaseUser = mockk<com.google.firebase.auth.FirebaseUser>(relaxed = true)
        every { firebaseUser.uid } returns uid
        every { firebaseUser.email } returns email
        every { firebaseUser.displayName } returns displayName

        val documentSnapshot = mockk<DocumentSnapshot>(relaxed = true)
        every { documentSnapshot.exists() } returns false
        every { userDoc.get() } returns Tasks.forResult(documentSnapshot)
        every { usersCollection.document(uid) } returns userDoc
        every { userDoc.set(any()) } returns Tasks.forResult(null)

        val result = userRepository.createUserProfile(firebaseUser)

        assertTrue(result.isSuccess)
        verify { userDoc.set(any()) }
    }

    @Test
    fun `test profile already exists (no duplicate)`() = runTest {
        val uid = "user_123"
        val email = "test@example.com"
        val displayName = "Test User"
        
        val firebaseUser = mockk<com.google.firebase.auth.FirebaseUser>(relaxed = true)
        every { firebaseUser.uid } returns uid
        every { firebaseUser.email } returns email
        every { firebaseUser.displayName } returns displayName

        val documentSnapshot = mockk<DocumentSnapshot>()
        
        every { usersCollection.document(uid) } returns userDoc
        every { documentSnapshot.exists() } returns true
        every { userDoc.get() } returns Tasks.forResult(documentSnapshot)

        // The implementation should check if document exists first before creating
        val result = userRepository.createUserProfile(firebaseUser)

        assertTrue(result.isSuccess)
        // Set shouldn't be called if exists
        verify(exactly = 0) { userDoc.set(any()) }
    }

    @Test
    fun `test credit deduction`() = runTest {
        val uid = "user_123"

        val result = userRepository.deductCredit(uid)

        assertTrue(result.isSuccess)
    }
}
