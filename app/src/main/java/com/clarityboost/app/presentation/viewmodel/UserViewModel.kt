package com.clarityboost.app.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clarityboost.app.data.model.UserModel
import com.clarityboost.app.domain.repository.AuthRepository
import com.clarityboost.app.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UserViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _userProfile = MutableStateFlow<UserModel?>(null)
    val userProfile: StateFlow<UserModel?> = _userProfile.asStateFlow()

    private val _remainingCredits = MutableStateFlow(0)
    val remainingCredits: StateFlow<Int> = _remainingCredits.asStateFlow()

    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.authStateFlow()
                .catch { /* ignore */ }
                .collectLatest { user ->
                if (user != null) {
                    userRepository.getUserProfile(user.uid)
                        .catch { 
                            val fallback = UserModel(
                                userId = user.uid,
                                email = user.email ?: "",
                                displayName = user.displayName ?: "User",
                                dailyCredits = 5
                            )
                            _userProfile.value = fallback
                            _remainingCredits.value = 5
                            _isPremium.value = false
                        }
                        .collectLatest { profile ->
                            val activeProfile = profile ?: UserModel(
                                userId = user.uid,
                                email = user.email ?: "",
                                displayName = user.displayName ?: "User",
                                dailyCredits = 5
                            )
                            _userProfile.value = activeProfile
                            _remainingCredits.value = activeProfile.dailyCredits
                            _isPremium.value = activeProfile.subscriptionType == "premium"
                        }
                } else {
                    val guestProfile = UserModel(
                        userId = "guest_user",
                        email = "guest@clarityboost.app",
                        displayName = "Guest User",
                        dailyCredits = 5
                    )
                    _userProfile.value = guestProfile
                    _remainingCredits.value = 5
                    _isPremium.value = false
                }
            }
        }
    }

    fun updateDisplayName(name: String) {
        val user = _userProfile.value ?: return
        viewModelScope.launch {
            userRepository.updateDisplayName(user.userId, name)
        }
    }
    
    fun deductCredit() {
        val user = _userProfile.value ?: return
        viewModelScope.launch {
            userRepository.deductCredit(user.userId)
        }
    }

    fun logout() {
        authRepository.logout()
    }
}
