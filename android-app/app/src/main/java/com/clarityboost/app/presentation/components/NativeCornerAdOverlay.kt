package com.clarityboost.app.presentation.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.clarityboost.app.ads.NativeAdLoader
import com.clarityboost.app.ads.NativeAdVisibilityManager
import com.clarityboost.app.domain.repository.UserRepository
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

@HiltViewModel
class NativeAdViewModel @Inject constructor(
    val nativeAdLoader: NativeAdLoader,
    val nativeAdVisibilityManager: NativeAdVisibilityManager,
    private val userRepository: UserRepository
) : ViewModel() {
    
    private val _isPremium = MutableStateFlow(false)
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    init {
        checkPremiumStatus()
    }

    private fun checkPremiumStatus() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        viewModelScope.launch {
            userRepository.getUserProfile(uid).collect { user ->
                _isPremium.value = (user?.subscriptionType == "premium")
            }
        }
    }
}

@Composable
fun BoxScope.NativeCornerAdOverlay(
    currentRoute: String,
    viewModel: NativeAdViewModel = hiltViewModel()
) {
    val nativeAd by viewModel.nativeAdLoader.nativeAd.collectAsState()
    val isPremium by viewModel.isPremium.collectAsState()
    
    val shouldShow = viewModel.nativeAdVisibilityManager.shouldShowNativeAd(currentRoute, isPremium)
    
    if (shouldShow) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 80.dp, start = 12.dp) // Adjusted to not overlap BottomNavBar
        ) {
            NativeCornerAdCard(
                nativeAd = nativeAd,
                isVisible = true,
                onDismiss = {
                    viewModel.nativeAdVisibilityManager.dismissAd()
                }
            )
        }
    }
}
