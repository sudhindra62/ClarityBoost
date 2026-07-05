package com.clarityboost.app.diagnostics.navigation

import androidx.navigation.NavController
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.core.AppHealthReporter

object SafeNavigationHandler {
    private const val TAG = "SafeNavHandler"

    fun navigateSafely(navController: NavController, route: String) {
        try {
            AppDiagnosticsLogger.i(TAG, "Navigating to: $route")
            navController.navigate(route) {
                launchSingleTop = true
                restoreState = true
            }
            ScreenHealthTracker.onScreenEntered(route)
        } catch (e: Exception) {
            AppDiagnosticsLogger.e(TAG, "Failed to navigate to: $route", e)
            AppHealthReporter.reportNavigationError("Route validation failed: $route", e)
        }
    }

    fun popBackStackSafely(navController: NavController) {
         try {
             AppDiagnosticsLogger.i(TAG, "Popping back stack")
             navController.popBackStack()
         } catch (e: Exception) {
             AppDiagnosticsLogger.e(TAG, "Failed to pop back stack", e)
             AppHealthReporter.reportNavigationError("Pop back stack failed", e)
         }
    }
}
