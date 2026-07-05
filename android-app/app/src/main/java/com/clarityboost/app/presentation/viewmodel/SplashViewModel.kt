package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.local.AppPreferencesManager
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val dataStoreManager: AppPreferencesManager
) : ViewModel() {

    private val _startDestination = MutableStateFlow<String?>(null)
    val startDestination: StateFlow<String?> = _startDestination.asStateFlow()

    init {
        determineStartDestination()
    }

    private fun determineStartDestination() {
        viewModelScope.launch {
            val isLoggedIn = firebaseAuth.currentUser != null
            if (isLoggedIn) {
                _startDestination.value = "home_screen"
            } else {
                val hasCompletedOnboarding = dataStoreManager.hasCompletedOnboarding().first()
                if (hasCompletedOnboarding) {
                    _startDestination.value = "auth_screen" 
                } else {
                    _startDestination.value = "onboarding_screen"
                }
            }
        }
    }
}
