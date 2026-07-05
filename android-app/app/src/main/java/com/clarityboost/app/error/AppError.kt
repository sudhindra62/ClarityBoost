package com.clarityboost.app.error

import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException

enum class AuthErrorType {
    INVALID_CREDENTIALS,
    EMAIL_ALREADY_EXISTS,
    SESSION_EXPIRED,
    USER_NOT_FOUND,
    UNKNOWN
}

enum class StorageErrorType {
    QUOTA_EXCEEDED,
    FILE_TOO_LARGE,
    INVALID_TYPE,
    UNAUTHORIZED,
    UNKNOWN
}

enum class BillingErrorType {
    PAYMENT_FAILED,
    ALREADY_OWNED,
    UNAVAILABLE,
    UNKNOWN
}

enum class EnhancementErrorType {
    PROCESSING_FAILED,
    TIMEOUT,
    UNSUPPORTED_FORMAT,
    UNKNOWN
}

sealed class AppError : Exception() {
    abstract val userFriendlyMessage: String
    abstract val shouldReport: Boolean

    data class NetworkError(
        val msg: String,
        val code: Int? = null,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = when (code) {
                429 -> "Too many requests, please wait."
                in 500..599 -> "Server error, try again later."
                else -> msg
            }
        override val message: String = msg
    }

    data class AuthError(
        val type: AuthErrorType,
        val errorMessage: String? = null,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = when (type) {
                AuthErrorType.INVALID_CREDENTIALS -> "Invalid credentials provided."
                AuthErrorType.EMAIL_ALREADY_EXISTS -> "An account with this email already exists."
                AuthErrorType.SESSION_EXPIRED -> "Your session has expired. Please log in again."
                AuthErrorType.USER_NOT_FOUND -> "User account not found."
                AuthErrorType.UNKNOWN -> errorMessage ?: "Authentication failed. Please try again."
            }
        override val message: String = errorMessage ?: "Auth Error: $type"
    }

    data class StorageError(
        val type: StorageErrorType,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = when (type) {
                StorageErrorType.QUOTA_EXCEEDED -> "Storage quota exceeded."
                StorageErrorType.FILE_TOO_LARGE -> "File is too large."
                StorageErrorType.INVALID_TYPE -> "Invalid file type."
                StorageErrorType.UNAUTHORIZED -> "You don't have permission to perform this action."
                StorageErrorType.UNKNOWN -> "A storage error occurred."
            }
        override val message: String = "Storage Error: $type"
    }

    data class BillingError(
        val type: BillingErrorType,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = when (type) {
                BillingErrorType.PAYMENT_FAILED -> "Payment failed. Please try again."
                BillingErrorType.ALREADY_OWNED -> "You already own this item."
                BillingErrorType.UNAVAILABLE -> "The billing service is currently unavailable."
                BillingErrorType.UNKNOWN -> "A billing error occurred."
            }
        override val message: String = "Billing Error: $type"
    }

    data class EnhancementError(
        val type: EnhancementErrorType,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = when (type) {
                EnhancementErrorType.PROCESSING_FAILED -> "Enhancement processing failed. Please try again."
                EnhancementErrorType.TIMEOUT -> "Enhancement timed out. Please try again."
                EnhancementErrorType.UNSUPPORTED_FORMAT -> "Unsupported image or video format."
                EnhancementErrorType.UNKNOWN -> "An error occurred during enhancement."
            }
        override val message: String = "Enhancement Error: $type"
    }

    data class UnknownError(
        val throwable: Throwable,
        override val shouldReport: Boolean = true
    ) : AppError() {
        override val userFriendlyMessage: String
            get() = "An unexpected error occurred: ${throwable.message ?: "Unknown Error"}"
        override val message: String = throwable.message ?: "Unknown Error"
    }
}
