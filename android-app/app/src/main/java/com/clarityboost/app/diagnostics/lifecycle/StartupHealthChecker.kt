package com.clarityboost.app.diagnostics.lifecycle

import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger
import com.clarityboost.app.diagnostics.performance.PerformanceProfiler

object StartupHealthChecker {
    private const val TAG = "StartupHealth"
    private const val STARTUP_THRESHOLD_MS = 2000L

    fun checkStartupPerformance(startupTimeMs: Long) {
        val message = "App startup took $startupTimeMs ms"
        if (startupTimeMs > STARTUP_THRESHOLD_MS) {
            AppDiagnosticsLogger.w(TAG, "Slow startup detected: $message")
        } else {
            AppDiagnosticsLogger.i(TAG, message)
        }
    }
}
