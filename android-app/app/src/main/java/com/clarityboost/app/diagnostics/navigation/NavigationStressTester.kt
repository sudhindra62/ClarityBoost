package com.clarityboost.app.diagnostics.navigation

import androidx.navigation.NavController
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object NavigationStressTester {
    private const val TAG = "NavStressTester"

    fun startStressTest(navController: NavController, routesToTest: List<String>) {
        AppDiagnosticsLogger.w(TAG, "Starting Navigation Stress Test. WARNING: For dev/debug only.")
        CoroutineScope(Dispatchers.Main).launch {
            for (i in 1..10) {
                for (route in routesToTest) {
                    AppDiagnosticsLogger.i(TAG, "Stress test navigating to: $route (Iteration $i)")
                    SafeNavigationHandler.navigateSafely(navController, route)
                    delay(500)
                }
            }
            AppDiagnosticsLogger.w(TAG, "Navigation Stress Test Completed.")
        }
    }
}
