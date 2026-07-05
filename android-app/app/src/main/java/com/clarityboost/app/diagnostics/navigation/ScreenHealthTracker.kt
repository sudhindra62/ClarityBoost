package com.clarityboost.app.diagnostics.navigation

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object ScreenHealthTracker {
    private const val TAG = "ScreenHealthTracker"
    private var currentScreen: String? = null

    fun onScreenEntered(screenName: String) {
        currentScreen = screenName
        AppDiagnosticsLogger.i(TAG, "Screen entered: $screenName")
    }

    fun onScreenExited(screenName: String) {
        AppDiagnosticsLogger.i(TAG, "Screen exited: $screenName")
    }

    fun getCurrentScreen(): String? {
        return currentScreen
    }
}
