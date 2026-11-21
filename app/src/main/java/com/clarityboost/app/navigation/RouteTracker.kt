package com.clarityboost.app.navigation
                         
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object RouteTracker {
    private const val TAG = "NavigationTracker"
    private val _currentRoute = MutableStateFlow<String>("")
    val currentRoute: StateFlow<String> = _currentRoute.asStateFlow()

    fun updateRoute(route: String) {
        Log.d(TAG, "Screen Transition: Navigating to $route")
        _currentRoute.value = route
    }
    
    fun getCurrentRoute(): String = _currentRoute.value
}

