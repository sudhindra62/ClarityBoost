package com.clarityboost.app.domain.repository

import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    suspend fun loginWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun signUpWithEmail(email: String, password: String): Result<FirebaseUser>
    suspend fun loginWithGoogle(idToken: String): Result<FirebaseUser>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    fun getCurrentUser(): FirebaseUser?
    fun logout()
    fun authStateFlow(): Flow<FirebaseUser?>
    suspend fun deleteAccount(): Result<Unit>
}
