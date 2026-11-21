package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.UserRepository
import com.clarityboost.app.error.ErrorHandler
import com.clarityboost.app.notification.FcmTokenManager
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AuthViewModelTest {

    private val authRepository = mock(AuthRepository::class.java)
    private val userRepository = mock(UserRepository::class.java)
    private val fcmTokenManager = mock(FcmTokenManager::class.java)
    private val performanceTracker = mock(PerformanceTracker::class.java)
    private val errorHandler = mock(ErrorHandler::class.java)

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var viewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        `when`(authRepository.authStateFlow()).thenReturn(flowOf(null))

        viewModel = AuthViewModel(
            authRepository = authRepository,
            userRepository = userRepository,
            fcmTokenManager = fcmTokenManager,
            performanceTracker = performanceTracker,
            errorHandler = errorHandler
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loginWithEmail_invalidCredentials_neverTransitionsToSuccess() = runTest(testDispatcher) {
        val exception = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "Invalid email or password")
        val appError = com.clarityboost.app.error.AppError.AuthError(com.clarityboost.app.error.AuthErrorType.INVALID_CREDENTIALS)

        `when`(authRepository.loginWithEmail("bad@example.com", "wrongpass"))
            .thenReturn(Result.failure(exception))
        `when`(errorHandler.mapFirebaseException(exception)).thenReturn(appError)
        `when`(errorHandler.handle(appError)).thenReturn("Invalid credentials provided.")

        viewModel.loginWithEmail("bad@example.com", "wrongpass")
        advanceUntilIdle()

        assertNotEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertEquals(AuthState.ERROR, viewModel.authState.value)
        assertEquals("Invalid credentials provided.", viewModel.errorMessage.value)
        assertNull(viewModel.currentUser.value)
        assertFalse(viewModel.isGuest.value)
    }

    @Test
    fun loginWithEmail_networkFailure_producesHonestErrorState() = runTest(testDispatcher) {
        val exception = FirebaseNetworkException("Network unavailable. Please check your connection.")
        val appError = com.clarityboost.app.error.AppError.NetworkError("Network error. Please check your internet connection.")

        `when`(authRepository.loginWithEmail("user@example.com", "password123"))
            .thenReturn(Result.failure(exception))
        `when`(errorHandler.mapFirebaseException(exception)).thenReturn(appError)
        `when`(errorHandler.handle(appError)).thenReturn("Network error. Please check your internet connection.")

        viewModel.loginWithEmail("user@example.com", "password123")
        advanceUntilIdle()

        assertNotEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertEquals(AuthState.ERROR, viewModel.authState.value)
        assertEquals("Network error. Please check your internet connection.", viewModel.errorMessage.value)
        assertNull(viewModel.currentUser.value)
    }

    @Test
    fun loginWithEmail_missingFirebaseConfigOrApiKey_neverAuthenticatesUser() = runTest(testDispatcher) {
        // Historical vulnerability: isDummyConfigOrApiKeyError previously intercepted this and falsely returned SUCCESS
        val exception = FirebaseException("Please verify that your Firebase API key is valid [FIS_AUTH_ERROR]")
        val appError = com.clarityboost.app.error.AppError.AuthError(
            com.clarityboost.app.error.AuthErrorType.UNKNOWN,
            "Invalid configuration or API key."
        )

        `when`(authRepository.loginWithEmail("config@example.com", "secret"))
            .thenReturn(Result.failure(exception))
        `when`(errorHandler.mapFirebaseException(exception)).thenReturn(appError)
        `when`(errorHandler.handle(appError)).thenReturn("Configuration error. Please try again.")

        viewModel.loginWithEmail("config@example.com", "secret")
        advanceUntilIdle()

        // MUST be ERROR, never SUCCESS
        assertNotEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertEquals(AuthState.ERROR, viewModel.authState.value)
        assertEquals("Configuration error. Please try again.", viewModel.errorMessage.value)
        assertNull(viewModel.currentUser.value)
        assertFalse(viewModel.isGuest.value)
    }

    @Test
    fun loginWithEmail_validCredentials_authenticatesSuccessfully() = runTest(testDispatcher) {
        val mockUser = mock(FirebaseUser::class.java)
        `when`(mockUser.uid).thenReturn("valid_user_uid_123")
        `when`(authRepository.loginWithEmail("valid@example.com", "correctpass"))
            .thenReturn(Result.success(mockUser))

        viewModel.loginWithEmail("valid@example.com", "correctpass")
        advanceUntilIdle()

        assertEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertNull(viewModel.errorMessage.value)
        assertFalse(viewModel.isGuest.value)
        verify(userRepository).createUserProfile(mockUser)
        verify(fcmTokenManager).refreshAndSaveToken("valid_user_uid_123")
    }

    @Test
    fun continueAsGuest_enablesGuestModeWithoutMasqueradingAsFirebaseAuth() = runTest(testDispatcher) {
        viewModel.continueAsGuest()

        assertEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertTrue(viewModel.isGuest.value)
        assertNull(viewModel.currentUser.value) // Genuinely unauthenticated, not a fake Firebase user
        assertNull(viewModel.errorMessage.value)
    }

    @Test
    fun errorRecovery_retryAfterFailure_succeedsCorrectly() = runTest(testDispatcher) {
        val exception = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_CREDENTIAL", "Bad password")
        val appError = com.clarityboost.app.error.AppError.AuthError(com.clarityboost.app.error.AuthErrorType.INVALID_CREDENTIALS)
        val mockUser = mock(FirebaseUser::class.java)
        `when`(mockUser.uid).thenReturn("retry_user_uid")

        `when`(authRepository.loginWithEmail("user@example.com", "wrong"))
            .thenReturn(Result.failure(exception))
        `when`(errorHandler.mapFirebaseException(exception)).thenReturn(appError)
        `when`(errorHandler.handle(appError)).thenReturn("Invalid credentials.")

        // First attempt fails
        viewModel.loginWithEmail("user@example.com", "wrong")
        advanceUntilIdle()
        assertEquals(AuthState.ERROR, viewModel.authState.value)

        // Reset state for retry
        viewModel.resetState()
        assertEquals(AuthState.IDLE, viewModel.authState.value)
        assertNull(viewModel.errorMessage.value)

        // Second attempt with correct credentials succeeds
        `when`(authRepository.loginWithEmail("user@example.com", "correct"))
            .thenReturn(Result.success(mockUser))
        viewModel.loginWithEmail("user@example.com", "correct")
        advanceUntilIdle()

        assertEquals(AuthState.SUCCESS, viewModel.authState.value)
        assertNull(viewModel.errorMessage.value)
    }

    @Test
    fun logout_resetsStateAndCleansUpTokens() = runTest(testDispatcher) {
        viewModel.continueAsGuest()
        assertTrue(viewModel.isGuest.value)

        viewModel.logout()
        advanceUntilIdle()

        assertEquals(AuthState.IDLE, viewModel.authState.value)
        assertFalse(viewModel.isGuest.value)
        assertNull(viewModel.currentUser.value)
        verify(fcmTokenManager).deleteToken()
        verify(authRepository).logout()
    }
}
