package com.clarityboost.app.diagnostics.core

object AppHealthReporter {
    private const val TAG = "HealthReporter"

    fun reportCrash(throwable: Throwable, contextInfo: String = "") {
        AppDiagnosticsLogger.e(TAG, "Crash detected: $contextInfo", throwable)
        // Here we could integrate Firebase Crashlytics natively if needed
    }

    fun reportANR(message: String) {
        AppDiagnosticsLogger.e(TAG, "ANR Risk Detected: $message")
    }

    fun reportPerformanceIssue(message: String) {
        AppDiagnosticsLogger.w(TAG, "Performance Issue: $message")
    }

    fun reportNavigationError(message: String, throwable: Throwable? = null) {
        AppDiagnosticsLogger.e(TAG, "Navigation Error: $message", throwable)
    }
}
