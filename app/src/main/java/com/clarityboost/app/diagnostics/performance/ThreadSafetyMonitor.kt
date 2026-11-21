package com.clarityboost.app.diagnostics.performance

import android.os.Looper
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

object ThreadSafetyMonitor {
    private const val TAG = "ThreadSafety"

    fun ensureMainThread(operationName: String) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            AppDiagnosticsLogger.e(TAG, "CRITICAL: Operation '$operationName' executed on background thread!")
            throw IllegalStateException("Operation '$operationName' must be executed on the main thread.")
        }
    }

    fun ensureBackgroundThread(operationName: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            AppDiagnosticsLogger.e(TAG, "CRITICAL: Heavy Operation '$operationName' executed on main thread!")
        }
    }
}
