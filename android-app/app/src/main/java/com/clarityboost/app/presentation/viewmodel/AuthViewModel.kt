package com.clarityboost.app.presentation.viewmodel

import com.clarityboost.app.analytics.PerformanceTracker
import com.clarityboost.app.analytics.PerformanceDashboardHelper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthState {
    IDLE, LOADING, SUCCESS, ERROR
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val fcmTokenManager: com.clarityboost.app.notification.FcmTokenManager,
    private val performanceTracker: PerformanceTracker,
    private val errorHandler: com.clarityboost.app.error.ErrorHandler
) : ViewModel() {

    private val _authState = MutableStateFlow(AuthState.IDLE)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    init {
        val trace = performanceTracker.startTrace(PerformanceDashboardHelper.TRACE_AUTH_CHECK_TIME)
        var isFirstCheck = true
        
        authRepository.authStateFlow().onEach { user ->
            if (isFirstCheck) {
                performanceTracker.stopTrace(trace)
                isFirstCheck = false
            }
            _currentUser.value = user
            if (user != null) {
                userRepository.createUserProfile(user)
                _authState.value = AuthState.SUCCESS
                fcmTokenManager.refreshAndSaveToken(user.uid)
            }
        }.launchIn(viewModelScope)
    }

    fun loginWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = AuthState.LOADING
            _errorMessage.value = null
            val result = authRepository.loginWithEmail(email, password)
            result.onSuccess { user ->
                userRepository.createUserProfile(user)
                fcmTokenManager.refreshAndSaveToken(user.uid)
                _authState.value = AuthState.SUCCESS
            }.onFailure { exception ->
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }
        }
    }

    fun signUpWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _authState.value = AuthState.LOADING
            _errorMessage.value = null
            val result = authRepository.signUpWithEmail(email, password)
            result.onSuccess { user ->
                userRepository.createUserProfile(user)
                fcmTokenManager.refreshAndSaveToken(user.uid)
                _authState.value = AuthState.SUCCESS
            }.onFailure { exception ->
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }
        }
    }

    fun loginWithGoogle(idToken: String) {
        viewModelScope.launch {
            _authState.value = AuthState.LOADING
            _errorMessage.value = null
            val result = authRepository.loginWithGoogle(idToken)
            result.onSuccess { user ->
                userRepository.createUserProfile(user)
                fcmTokenManager.refreshAndSaveToken(user.uid)
                _authState.value = AuthState.SUCCESS
            }.onFailure { exception ->
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }
        }
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _authState.value = AuthState.LOADING
            _errorMessage.value = null
            val result = authRepository.sendPasswordReset(email)
            result.onSuccess {
                _authState.value = AuthState.IDLE
                onSuccess()
            }.onFailure { exception ->
                _authState.value = AuthState.ERROR
                val appError = if (exception is Exception) errorHandler.mapFirebaseException(exception) else com.clarityboost.app.error.AppError.UnknownError(exception)
                _errorMessage.value = errorHandler.handle(appError)
            }
        }
    }

    fun resetState() {
        _authState.value = AuthState.IDLE
        _errorMessage.value = null
    }

    fun logout() {
        viewModelScope.launch {
            fcmTokenManager.deleteToken()
            authRepository.logout()
        }
    }
}
