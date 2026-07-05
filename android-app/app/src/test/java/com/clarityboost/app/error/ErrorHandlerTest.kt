package com.clarityboost.app.error

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.clarityboost.app.analytics.AnalyticsManager
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthException
import io.mockk.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(manifest=Config.NONE)
class ErrorHandlerTest {

    private lateinit var analyticsManager: AnalyticsManager
    private lateinit var errorHandler: ErrorHandler

    @Before
    fun setup() {
        analyticsManager = mockk(relaxed = true)
        errorHandler = ErrorHandler(analyticsManager)
    }

    @After
    fun teardown() {
        unmockkAll()
    }

    @Test
    fun `test Firebase exception mapped to correct AppError`() {
        val authException = mockk<FirebaseAuthInvalidCredentialsException>(relaxed = true)
        val appError = errorHandler.mapFirebaseException(authException)
        
        assertTrue(appError is AppError.AuthError)
        assertEquals(AuthErrorType.INVALID_CREDENTIALS, (appError as AppError.AuthError).type)
        
        val collisionException = mockk<FirebaseAuthUserCollisionException>(relaxed = true)
        val collisionError = errorHandler.mapFirebaseException(collisionException)
        assertTrue(collisionError is AppError.AuthError)
        assertEquals(AuthErrorType.EMAIL_ALREADY_EXISTS, (collisionError as AppError.AuthError).type)
        
        val expiredException = mockk<FirebaseAuthException>(relaxed = true)
        every { expiredException.errorCode } returns "ERROR_SESSION_EXPIRED"
        
        val expiredError = errorHandler.mapFirebaseException(expiredException)
        assertTrue(expiredError is AppError.AuthError)
        assertEquals(AuthErrorType.SESSION_EXPIRED, (expiredError as AppError.AuthError).type)
    }

    @Test
    fun `test user-friendly message returned for every error type`() {
        val authError = AppError.AuthError(AuthErrorType.INVALID_CREDENTIALS)
        assertEquals("Invalid credentials provided.", authError.userFriendlyMessage)

        val networkError = AppError.NetworkError("Server Error", 500)
        assertEquals("Server error, try again later.", networkError.userFriendlyMessage)

        val billingError = AppError.BillingError(BillingErrorType.PAYMENT_FAILED)
        assertEquals("Payment failed. Please try again.", billingError.userFriendlyMessage)
        
        val enhancementError = AppError.EnhancementError(EnhancementErrorType.PROCESSING_FAILED)
        assertEquals("Enhancement processing failed. Please try again.", enhancementError.userFriendlyMessage)
    }
}
