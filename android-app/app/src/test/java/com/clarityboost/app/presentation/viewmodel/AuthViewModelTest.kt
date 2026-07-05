package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.UserRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private lateinit var authViewModel: AuthViewModel
    private lateinit var authRepository: AuthRepository
    private lateinit var userRepository: UserRepository
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        authRepository = mockk(relaxed = true)
        userRepository = mockk(relaxed = true)
        val fcmTokenManager: com.clarityboost.app.notification.FcmTokenManager = mockk(relaxed = true)
        val perfTracker: com.clarityboost.app.analytics.PerformanceTracker = mockk(relaxed = true)
        val errorHandler: com.clarityboost.app.error.ErrorHandler = mockk(relaxed = true)
        
        authViewModel = AuthViewModel(authRepository, userRepository, fcmTokenManager, perfTracker, errorHandler)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `test state transitions IDLE to LOADING to SUCCESS`() = runTest {
        val email = "test@example.com"
        val password = "password"

        coEvery { authRepository.loginWithEmail(email, password) } returns Result.success(mockk(relaxed = true))

        // Initial state
        assertTrue(authViewModel.authState.value == AuthState.IDLE)

        authViewModel.loginWithEmail(email, password)
        
        // Advance dispatcher to execute coroutine
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(authViewModel.authState.value == AuthState.SUCCESS)
    }

    @Test
    fun `test state transitions IDLE to LOADING to ERROR`() = runTest {
        val email = "test@example.com"
        val password = "wrongpassword"
        val exception = Exception("Invalid credentials")

        coEvery { authRepository.loginWithEmail(email, password) } returns Result.failure(exception)

        // Initial state
        assertTrue(authViewModel.authState.value == AuthState.IDLE)

        authViewModel.loginWithEmail(email, password)

        // Advance dispatcher to execute coroutine
        testDispatcher.scheduler.advanceUntilIdle()

        val currentState = authViewModel.authState.value
        assertTrue(currentState == AuthState.ERROR)
    }

}
