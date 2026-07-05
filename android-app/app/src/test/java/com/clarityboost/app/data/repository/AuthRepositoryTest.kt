package com.clarityboost.app.data.repository

import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.android.gms.tasks.Tasks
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
class AuthRepositoryTest {

    private lateinit var authRepository: AuthRepositoryImpl
    private lateinit var firebaseAuth: FirebaseAuth

    @Before
    fun setup() {
        firebaseAuth = mockk(relaxed = true)
        authRepository = AuthRepositoryImpl(firebaseAuth)

        mockkStatic(Tasks::class)
    }

    @Test
    fun `test login success`() = runTest {
        val email = "test@example.com"
        val password = "password123"
        val mockResult = mockk<AuthResult>(relaxed = true)

        every { firebaseAuth.signInWithEmailAndPassword(email, password) } returns Tasks.forResult(mockResult)

        val result = authRepository.loginWithEmail(email, password)

        assertTrue(result.isSuccess)
        verify { firebaseAuth.signInWithEmailAndPassword(email, password) }
    }

    @Test
    fun `test login failure`() = runTest {
        val email = "test@example.com"
        val password = "wrongpassword"
        val exception = Exception("Invalid credentials")

        every { firebaseAuth.signInWithEmailAndPassword(email, password) } returns Tasks.forException(exception)

        val result = authRepository.loginWithEmail(email, password)

        assertTrue(result.isFailure)
        assertEquals(exception.message, result.exceptionOrNull()?.message)
    }

    @Test
    fun `test signup with existing email`() = runTest {
        val email = "test@example.com"
        val password = "password123"
        val exception = Exception("The email address is already in use by another account.")

        every { firebaseAuth.createUserWithEmailAndPassword(email, password) } returns Tasks.forException(exception)

        val result = authRepository.signUpWithEmail(email, password)

        assertTrue(result.isFailure)
        assertEquals(exception.message, result.exceptionOrNull()?.message)
    }

    @Test
    fun `test Google sign-in`() = runTest {
        val idToken = "mock_google_id_token"
        val mockResult = mockk<AuthResult>(relaxed = true)
        val mockUser = mockk<FirebaseUser>(relaxed = true)
        every { mockResult.user } returns mockUser

        // Using mockk to mock the credential building since it's a static method usually, 
        // but let's assume the implementation uses generic Tasks.forResult
        val credential = mockk<com.google.firebase.auth.AuthCredential>(relaxed = true)
        
        // This is a simplified representation depending on how Google credential is created
        mockkStatic(com.google.firebase.auth.GoogleAuthProvider::class)
        every { com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null) } returns credential
        every { firebaseAuth.signInWithCredential(credential) } returns Tasks.forResult(mockResult)

        val result = authRepository.loginWithGoogle(idToken)

        assertTrue(result.isSuccess)
    }
}
