package com.clarityboost.app.error

import com.android.billingclient.api.BillingClient
import com.clarityboost.app.analytics.AnalyticsManager
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.storage.StorageException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ErrorHandler @Inject constructor(
    private val analyticsManager: AnalyticsManager
) {
    fun handle(error: AppError): String {
        if (error.shouldReport) {
            FirebaseCrashlytics.getInstance().recordException(error)
            AppLogger.e("ErrorHandler", error.message ?: "Unknown AppError", error)
        }
        
        // Log to Firebase Analytics as non-fatal event
        analyticsManager.logEvent(
            com.clarityboost.app.analytics.AnalyticsEvent.Error(
                errorType = error.javaClass.simpleName,
                errorMessage = error.message ?: ""
            )
        )
        
        return error.userFriendlyMessage
    }

    fun mapFirebaseException(e: Exception): AppError {
        return when (e) {
            is FirebaseAuthInvalidCredentialsException -> AppError.AuthError(AuthErrorType.INVALID_CREDENTIALS)
            is FirebaseAuthUserCollisionException -> AppError.AuthError(AuthErrorType.EMAIL_ALREADY_EXISTS)
            is FirebaseAuthInvalidUserException -> AppError.AuthError(AuthErrorType.USER_NOT_FOUND)
            is com.google.firebase.FirebaseNetworkException -> AppError.NetworkError("Network error. Please check your internet connection.", code = null)
            is FirebaseAuthException -> {
                when (e.errorCode) {
                    "ERROR_SESSION_EXPIRED" -> AppError.AuthError(AuthErrorType.SESSION_EXPIRED)
                    "ERROR_OPERATION_NOT_ALLOWED" -> AppError.AuthError(AuthErrorType.UNKNOWN, "Email/Password sign-in is disabled. Please enable it in the Firebase Console.")
                    else -> AppError.AuthError(AuthErrorType.UNKNOWN, e.message)
                }
            }
            is StorageException -> mapStorageException(e)
            is FirebaseException -> AppError.UnknownError(e)
            else -> AppError.UnknownError(e)
        }
    }

    fun mapBillingException(code: Int): AppError {
        return when (code) {
            BillingClient.BillingResponseCode.USER_CANCELED -> AppError.BillingError(BillingErrorType.PAYMENT_FAILED, shouldReport = false)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> AppError.BillingError(BillingErrorType.ALREADY_OWNED, shouldReport = false)
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED -> AppError.BillingError(BillingErrorType.UNAVAILABLE)
            else -> AppError.BillingError(BillingErrorType.UNKNOWN)
        }
    }

    fun mapStorageException(e: StorageException): AppError {
        return when (e.errorCode) {
            StorageException.ERROR_QUOTA_EXCEEDED -> AppError.StorageError(StorageErrorType.QUOTA_EXCEEDED)
            StorageException.ERROR_NOT_AUTHORIZED -> AppError.StorageError(StorageErrorType.UNAUTHORIZED)
            else -> AppError.StorageError(StorageErrorType.UNKNOWN)
        }
    }
}
