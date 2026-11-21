package com.clarityboost.app.navigation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class PendingDeepLinkViewModel @Inject constructor() : ViewModel() {
    private val _pendingDeepLink = MutableStateFlow<DeepLinkDestination?>(null)
    val pendingDeepLink: StateFlow<DeepLinkDestination?> = _pendingDeepLink.asStateFlow()

    fun setPendingDeepLink(destination: DeepLinkDestination) {
        _pendingDeepLink.value = destination
    }

    fun consumePendingDeepLink(): DeepLinkDestination? {
        val current = _pendingDeepLink.value
        _pendingDeepLink.value = null
        return current
    }

    fun clearPendingDeepLink() {
        _pendingDeepLink.value = null
    }
}
